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
import scala.concurrent.duration.DurationInt

trait ManagedWSConnectionHighLevel[F[_]] {
  def get: F[(WSConnectionHighLevel[F], F[Unit])]
}

object ManagedWSConnectionHighLevel {
  def make[F[_] : Ref.Make : Async : Console](clientBuilder: Resource[F, WSConnectionHighLevel[F]], queue: Queue[F, String]): Resource[F, ManagedWSConnectionHighLevel[F]] = {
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

    def receiveLoop(client: WSConnectionHighLevel[F], queue: Queue[F, String]) = {
      def loop: F[Unit] =
        client.receive.flatMap {
          case Some(WSFrame.Text(message, _)) => queue.offer(message) *> loop
          case _ => Applicative[F].unit
        }

      loop *> Console[F].println("Received CLOSED")
    }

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
            // TODO Все кейсы раскрыть
            case st @ ConnectionState.Dropped =>
              st -> clientDef.complete(Left(new java.util.concurrent.CancellationException)).as(false)
            case ConnectionState.Connecting(_, fiberDeferred, fiberErrorDeferred) =>
              ConnectionState.Connected(client, fiberDeferred, fiberErrorDeferred) -> (clientDef.complete(Right(client)) *> Console[F].println("Deferred completed")).as(true)
          }.flatMap { clientCreated =>
            if (clientCreated)
              receiveLoop(client, queue) *>
                managedConnectionState.update {
                  case ConnectionState.Dropped => ConnectionState.Dropped
                  case _ => ConnectionState.Disconnected } *>
                Console[F].println("Receiving STOPPED")
            else
              Applicative[F].unit
          }
        }
        // Acquisition failed
        // or receiveLoop failed. In case it was failed it's ok – fiber is shutting itself down
        .guarantee(managedConnectionState.update {
          case st @ ConnectionState.Dropped => st
          case _ => ConnectionState.Disconnected
        })
        .onCancel {
          clientDef.complete(Left(new java.util.concurrent.CancellationException)).void
        }.onError { e =>
          clientDef.complete(Left(e)).void
        }
        .handleErrorWith {
          // Server disconnected (Incoming CLOSE because of timeout)
          case ex: java.lang.IllegalArgumentException if ex.getMessage == "statusCode" =>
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
              fiber.join.void
                .timeout(5.seconds) // Should not happen normally. Server proactively closes connection right after the last data frame (game finished)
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
          ConnectionState.Dropped -> ().pure[F]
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
                        (new java.util.concurrent.CancellationException: Throwable)
                          .asLeft[WSConnectionHighLevel[F]]
                          .pure[F]
                          .map((_, Applicative[F].unit))
                      st -> raiseCancellation
                  }.flatMap { case (eitherWs, errorF) => eitherWs.liftTo[F].map(ws => (ws, errorF)) }
                }
              }
            }
          }
      }
    }.onFinalizeCase(ResourceDebug.onFinalize[F]("AllocatedClient"))
  }
}