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

sealed trait ManagedConnectionState[F[_]]

object ManagedConnectionState {
  case class Disconnected[F[_]]() extends ManagedConnectionState[F]
  case class Connected[F[_]](
    connection: WSConnectionHighLevel[F],
    fiberDeferred: Deferred[F, Fiber[F, Throwable, Unit]],
    fiberErrorDeferred: Deferred[F, Throwable]
  ) extends ManagedConnectionState[F]
  case class Connecting[F[_]](
    connectionDeferred: Deferred[F, Either[Throwable, WSConnectionHighLevel[F]]],
    fiberDeferred: Deferred[F, Fiber[F, Throwable, Unit]],
    fiberErrorDeferred: Deferred[F, Throwable]
  ) extends ManagedConnectionState[F]
  case class Dropped[F[_]]() extends ManagedConnectionState[F]
} // Connecting? Disconnected?

trait ManagedWSConnectionHighLevel[F[_]] {
  def get: F[(WSConnectionHighLevel[F], F[Unit])]
}

object ManagedWSConnectionHighLevel {
  def make[F[_] : Ref.Make : Async : Console](clientBuilder: Resource[F, WSConnectionHighLevel[F]], queue: Queue[F, String]): Resource[F, ManagedWSConnectionHighLevel[F]] = {
    def receiveLoop(client: WSConnectionHighLevel[F], queue: Queue[F, String]) = {
      def loop: F[Unit] =
        client.receive.flatMap {
          case Some(WSFrame.Text(message, _)) => queue.offer(message) *> loop
          case _ => Applicative[F].unit
        }

      loop *> Console[F].println("Received CLOSED")
    }

    // In order to release resource, we need for this to finish
    def receivingProcess(
      managedConnectionState: Ref[F, ManagedConnectionState[F]],
      clientDef: Deferred[F, Either[Throwable, WSConnectionHighLevel[F]]],
      fiberErrorDef: Deferred[F, Throwable],
      queue: Queue[F, String]
    ): F[Unit] = {
      clientBuilder
        .onFinalizeCase(ResourceDebug.onFinalize[F]("ReceivingProcess")(_))
        .use { client =>
          managedConnectionState.flatModify {
            // Все кейсы раскрыть
            case st @ ManagedConnectionState.Dropped() =>
              st -> clientDef.complete(Left(new java.util.concurrent.CancellationException)).as(false)
            case ManagedConnectionState.Connecting(_, fiberDeferred, fiberErrorDeferred) =>
              ManagedConnectionState.Connected(client, fiberDeferred, fiberErrorDeferred) -> (clientDef.complete(Right(client)) *> Console[F].println("Deferred completed")).as(true)
          }.flatMap { clientCreated =>
            if (clientCreated)
              receiveLoop(client, queue) *>
                managedConnectionState.update {
                  case ManagedConnectionState.Dropped() => ManagedConnectionState.Dropped()
                  case _ => ManagedConnectionState.Disconnected() } *>
                Console[F].println("Receiving STOPPED")
            else
              ().pure[F]
          }
        }
        // Acquisition failed
        // or receiveLoop failed. In case it was failed it's ok – fiber is shutting itself down
        .guarantee(managedConnectionState.update {
          case st @ ManagedConnectionState.Dropped() => st
          case _ => ManagedConnectionState.Disconnected()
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
    }

    Resource.makeCase {
      Ref.of[F, ManagedConnectionState[F]](ManagedConnectionState.Disconnected[F]())
    } { case (stateRef, exitCase) =>
      def cancelJoinFiber(fiberDef: Deferred[F, Fiber[F, Throwable, Unit]]): F[Unit] =
        fiberDef.get.flatMap { fiber =>
          exitCase match {
            case ExitCase.Succeeded =>
              fiber.join.void
                .timeout(5.seconds) // Should not happen. Server proactively closes connection right after the last data frame (game finished)
                .handleErrorWith { _ => fiber.cancel }
            case _ => fiber.cancel
          }
        }

      stateRef.flatModify {
        case ManagedConnectionState.Connecting(_, fiberDef, _) =>
          ManagedConnectionState.Dropped[F]() -> cancelJoinFiber(fiberDef)
        case ManagedConnectionState.Connected(_, fiberDef, _) =>
          ManagedConnectionState.Dropped[F]() -> cancelJoinFiber(fiberDef)
        case _ =>
          ManagedConnectionState.Dropped[F]() -> ().pure[F]
      }
    }.map { stateRef =>
      new ManagedWSConnectionHighLevel[F] {
        def get: F[(WSConnectionHighLevel[F], F[Unit])] =
          Deferred[F, Fiber[F, Throwable, Unit]].flatMap { newFiberDef =>
            Deferred[F, Either[Throwable, WSConnectionHighLevel[F]]].flatMap { newClientDef =>
              Deferred[F, Throwable].flatMap { newFiberErrorDef =>
                MonadCancel[F].uncancelable { poll =>
                  stateRef.flatModify {
                    case ManagedConnectionState.Disconnected() =>
                      val spawnReceiver =
                        receivingProcess(stateRef, newClientDef, newFiberErrorDef, queue).start
                          .flatMap(newFiberDef.complete) *> poll(newClientDef.get)
                          .map((_, newFiberErrorDef.get.flatMap(_.raiseError[F, Unit])))
                      ManagedConnectionState.Connecting(newClientDef, newFiberDef, newFiberErrorDef) -> spawnReceiver

                    case st @ ManagedConnectionState.Connecting(clientDef, _, fiberErrorDef) =>
                      st -> poll(clientDef.get).map((_, fiberErrorDef.get.flatMap(_.raiseError[F, Unit])))

                    case st @ ManagedConnectionState.Connected(allocatedClient, _, fiberErrorDef) =>
                      val fa =
                        allocatedClient
                          .asRight[Throwable]
                          .pure[F]
                          .map((_, fiberErrorDef.get.flatMap(_.raiseError[F, Unit])))
                      st -> fa

                    case st @ ManagedConnectionState.Dropped() =>
                      val fa =
                        (new java.util.concurrent.CancellationException: Throwable)
                          .asLeft[WSConnectionHighLevel[F]]
                          .pure[F]
                          .map((_, ().pure[F]))
                      st -> fa
                  }.flatMap { case (eitherWs, errorF) => eitherWs.liftTo[F].map(ws => (ws, errorF)) }
                }
              }
            }
          }
      }
    }.onFinalizeCase(ResourceDebug.onFinalize[F]("AllocatedClient"))
  }
}