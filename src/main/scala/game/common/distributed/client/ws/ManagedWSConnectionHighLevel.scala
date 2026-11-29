package game.common.distributed.client.ws

import cats.effect.implicits.{genSpawnOps, genTemporalOps, monadCancelOps_}
import cats.effect.kernel.Resource.ExitCase
import cats.effect.kernel.{Ref, Resource}
import cats.effect.std.{Console, Queue}
import cats.effect._
import cats.implicits.{catsSyntaxApplicativeError, catsSyntaxApplicativeErrorId, catsSyntaxApplicativeId, catsSyntaxApplyOps, toFunctorOps}
import cats.syntax.either._
import cats.syntax.flatMap._
import cats.Applicative
import game.common.ResourceDebug
import org.http4s.client.websocket.{WSConnectionHighLevel, WSFrame}

import scala.concurrent.CancellationException
import scala.concurrent.duration.DurationInt

trait ManagedWSConnectionHighLevel[F[_]] {
  def get: F[(WSConnectionHighLevel[F], F[Unit])]
}

// TODO Remove Debug
object ManagedWSConnectionHighLevel {
  def make[F[_] : Ref.Make : Async : Console](
    clientBuilder: Resource[F, WSConnectionHighLevel[F]],
    queue: Queue[F, String]
  ): Resource[F, ManagedWSConnectionHighLevel[F]] = {

    sealed trait ConnectionState
    object ConnectionState {
      case object Disconnected extends ConnectionState
      case class Connected(
        connection: WSConnectionHighLevel[F],
        fiberDeferred: Deferred[F, Fiber[F, Throwable, Unit]],
        fiberErrorDeferred: Deferred[F, Throwable]
      ) extends ConnectionState
      case class Connecting(
        connectionDeferred: Deferred[F, Either[Throwable, WSConnectionHighLevel[F]]],
        fiberDeferred: Deferred[F, Fiber[F, Throwable, Unit]],
        fiberErrorDeferred: Deferred[F, Throwable]
      ) extends ConnectionState
      case object Dropped extends ConnectionState
    }

    def receiveData(client: WSConnectionHighLevel[F], queue: Queue[F, String]) =
      client
        .receiveStream
        .evalMap {
          case WSFrame.Text(message, _) =>
            queue.offer(message)
          case unexpectedFrame =>
            new IllegalStateException(s"Unexpected WebSocket frame: $unexpectedFrame").raiseError[F, Unit]
        }
        .compile
        .drain *> Console[F].println("Received CLOSED")

    // In order to release resource, we need for this to finish
    def connection(
      managedConnectionState: Ref[F, ConnectionState],
      clientDef: Deferred[F, Either[Throwable, WSConnectionHighLevel[F]]],
      fiberErrorDef: Deferred[F, Throwable],
      queue: Queue[F, String]
    ): F[Unit] =
      clientBuilder
        .onFinalizeCase(ResourceDebug.onFinalize[F]("ReceivingProcess")(_))
        .use { client =>
          managedConnectionState.flatModify {
            case st @ ConnectionState.Dropped =>
              val completeFiberWithError =
                clientDef.complete(Left(new CancellationException)).as(false)
              st -> completeFiberWithError
            case ConnectionState.Connecting(_, fiberDeferred, fiberErrorDeferred) =>
              val completeFiberWithClient =
                clientDef.complete(Right(client)).as(true)
              ConnectionState.Connected(client, fiberDeferred, fiberErrorDeferred) -> completeFiberWithClient
            case st =>
              val completeFiberWithError =
                clientDef
                  .complete(Left(new IllegalStateException(s"Unexpected WebSocket connection state: $st")))
                  .as(false)
              st -> completeFiberWithError
          }
          .flatMap { clientCreated =>
            if (clientCreated)
              receiveData(client, queue) *>
                managedConnectionState.update {
                  case ConnectionState.Dropped => ConnectionState.Dropped
                  case _ => ConnectionState.Disconnected } *>
                Console[F].println("Receiving STOPPED")
            else
              Applicative[F].unit
          }
        }
        // Acquisition failed (client has been created at all, receiveData hasn't been started)
        // or receiveData failed. The latter case is ok – fiber is shutting itself down
        .guarantee(managedConnectionState.update {
          case st @ ConnectionState.Dropped => st
          case _ => ConnectionState.Disconnected
        })
        .onCancel {
          clientDef.complete(Left(new CancellationException)).void
        }
        .onError { e =>
          clientDef.complete(Left(e)).void
        }
        .handleErrorWith {
          // Server disconnected (e.g. incoming CLOSE because of inactivity timeout)
          case ex: IllegalArgumentException if ex.getMessage == "statusCode" =>
            Console[F].println("Server disconnected (timeout)") *> Applicative[F].unit
          case ex =>
            fiberErrorDef.complete(ex).void
        }

    Resource.makeCase {
      Ref.of[F, ConnectionState](ConnectionState.Disconnected)
    } { case (stateRef, exitCase) =>
      def cancelJoinFiber(fiberDef: Deferred[F, Fiber[F, Throwable, Unit]]): F[Unit] =
        fiberDef.get.flatMap { fiber =>
          exitCase match {
            case ExitCase.Succeeded =>
              // Timeout is a protection measure (not expected). Graceful connection shutdown is expected (.join.void),
              // because server proactively closes connection right after the last data frame (game finished).
              fiber.join.void
                .timeout(5.seconds)
                .handleErrorWith { _ => fiber.cancel }
            case _ => fiber.cancel
          }
        }

      stateRef.flatModify {
        case ConnectionState.Connecting(_, fiberDef, _) =>
          ConnectionState.Dropped -> cancelJoinFiber(fiberDef)
        case ConnectionState.Connected(_, fiberDef, _) =>
          ConnectionState.Dropped -> cancelJoinFiber(fiberDef)
        case _ =>
          ConnectionState.Dropped -> Applicative[F].unit
      }
    }.map { stateRef =>
      new ManagedWSConnectionHighLevel[F] {
        def get: F[(WSConnectionHighLevel[F], F[Unit])] =
          Deferred[F, Fiber[F, Throwable, Unit]].flatMap { newFiberDef =>
            Deferred[F, Either[Throwable, WSConnectionHighLevel[F]]].flatMap { newConnectionDef =>
              Deferred[F, Throwable].flatMap { newFiberErrorDef =>
                MonadCancel[F].uncancelable { poll =>
                  stateRef.flatModify {
                    case ConnectionState.Disconnected =>
                      val establishConnection =
                        connection(stateRef, newConnectionDef, newFiberErrorDef, queue).start
                          .flatMap(newFiberDef.complete) *> poll(newConnectionDef.get)
                          .map((_, newFiberErrorDef.get.flatMap(_.raiseError[F, Unit])))
                      ConnectionState.Connecting(newConnectionDef, newFiberDef, newFiberErrorDef) -> establishConnection

                    case st @ ConnectionState.Connecting(clientDef, _, fiberErrorDef) =>
                      val waitForEstablishedConnectionOrRaiseError =
                        poll(clientDef.get).map((_, fiberErrorDef.get.flatMap(_.raiseError[F, Unit])))
                      st -> waitForEstablishedConnectionOrRaiseError

                    case st @ ConnectionState.Connected(connection, _, fiberErrorDef) =>
                      val returnEstablishedConnectionOrRaiseErrorIfAny =
                        connection
                          .asRight[Throwable]
                          .pure[F]
                          .map((_, fiberErrorDef.get.flatMap(_.raiseError[F, Unit])))
                      st -> returnEstablishedConnectionOrRaiseErrorIfAny

                    case st @ ConnectionState.Dropped =>
                      val raiseCancellation =
                        (new CancellationException: Throwable)
                          .asLeft[WSConnectionHighLevel[F]]
                          .pure[F]
                          .map((_, Applicative[F].unit))
                      st -> raiseCancellation
                  }
                  .flatMap { case (eitherWs, errorF) => eitherWs.liftTo[F].map(ws => (ws, errorF)) }
                }
              }
            }
          }
      }
    }.onFinalizeCase(ResourceDebug.onFinalize[F]("AllocatedClient"))
  }
}