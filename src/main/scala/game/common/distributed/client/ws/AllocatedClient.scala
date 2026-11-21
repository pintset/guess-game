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

sealed trait AllocatedClientState[F[_]]

object AllocatedClientState {
  case class Empty[F[_]]() extends AllocatedClientState[F]
  case class Current[F[_]](
    client: WSConnectionHighLevel[F],
    fiberDeferred: Deferred[F, Fiber[F, Throwable, Unit]],
    fiberErrorDeferred: Deferred[F, Throwable]
  ) extends AllocatedClientState[F]
  case class Creating[F[_]](
    clientDeferred: Deferred[F, Either[Throwable, WSConnectionHighLevel[F]]],
    fiberDeferred: Deferred[F, Fiber[F, Throwable, Unit]],
    fiberErrorDeferred: Deferred[F, Throwable]
  ) extends AllocatedClientState[F]
  case class Released[F[_]]() extends AllocatedClientState[F]
} // Connecting? Disconnected?

trait AllocatedClient[F[_]] {
  def get: F[(WSConnectionHighLevel[F], F[Unit])]
}

object AllocatedClient {
  def make[F[_] : Ref.Make : Async : Console](clientBuilder: Resource[F, WSConnectionHighLevel[F]], queue: Queue[F, String]): Resource[F, AllocatedClient[F]] = {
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
      allocatedClientState: Ref[F, AllocatedClientState[F]],
      clientDef: Deferred[F, Either[Throwable, WSConnectionHighLevel[F]]],
      fiberErrorDef: Deferred[F, Throwable],
      queue: Queue[F, String]
    ): F[Unit] = {
      clientBuilder
        .onFinalizeCase(ResourceDebug.onFinalize[F]("ReceivingProcess")(_))
        .use { client =>
          allocatedClientState.flatModify {
            // Все кейсы раскрыть
            case st @ AllocatedClientState.Released() =>
              st -> clientDef.complete(Left(new java.util.concurrent.CancellationException)).as(false)
            case AllocatedClientState.Creating(_, fiberDeferred, fiberErrorDeferred) =>
              AllocatedClientState.Current(client, fiberDeferred, fiberErrorDeferred) -> (clientDef.complete(Right(client)) *> Console[F].println("Deferred completed")).as(true)
          }.flatMap { clientCreated =>
            if (clientCreated)
              receiveLoop(client, queue) *>
                allocatedClientState.update {
                  case AllocatedClientState.Released() => AllocatedClientState.Released()
                  case _ => AllocatedClientState.Empty() } *>
                Console[F].println("Receiving STOPPED")
            else
              ().pure[F]
          }
        }
        // Acquisition failed
        // or receiveLoop failed. In case it was failed it's ok – fiber is shutting itself down
        .guarantee(allocatedClientState.update {
          case st @ AllocatedClientState.Released() => st
          case _ => AllocatedClientState.Empty()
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
      Ref.of[F, AllocatedClientState[F]](AllocatedClientState.Empty[F]())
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
        case AllocatedClientState.Creating(_, fiberDef, _) =>
          AllocatedClientState.Released[F]() -> cancelJoinFiber(fiberDef)
        case AllocatedClientState.Current(_, fiberDef, _) =>
          AllocatedClientState.Released[F]() -> cancelJoinFiber(fiberDef)
        case _ =>
          AllocatedClientState.Released[F]() -> ().pure[F]
      }
    }.map { stateRef =>
      new AllocatedClient[F] {
        def get: F[(WSConnectionHighLevel[F], F[Unit])] =
          Deferred[F, Fiber[F, Throwable, Unit]].flatMap { newFiberDef =>
            Deferred[F, Either[Throwable, WSConnectionHighLevel[F]]].flatMap { newClientDef =>
              Deferred[F, Throwable].flatMap { newFiberErrorDef =>
                MonadCancel[F].uncancelable { poll =>
                  stateRef.flatModify {
                    case AllocatedClientState.Empty() =>
                      val spawnReceiver =
                        receivingProcess(stateRef, newClientDef, newFiberErrorDef, queue).start
                          .flatMap(newFiberDef.complete) *> poll(newClientDef.get)
                          .map((_, newFiberErrorDef.get.flatMap(_.raiseError[F, Unit])))
                      AllocatedClientState.Creating(newClientDef, newFiberDef, newFiberErrorDef) -> spawnReceiver

                    case st @ AllocatedClientState.Creating(clientDef, _, fiberErrorDef) =>
                      st -> poll(clientDef.get).map((_, fiberErrorDef.get.flatMap(_.raiseError[F, Unit])))

                    case st @ AllocatedClientState.Current(allocatedClient, _, fiberErrorDef) =>
                      val fa =
                        allocatedClient
                          .asRight[Throwable]
                          .pure[F]
                          .map((_, fiberErrorDef.get.flatMap(_.raiseError[F, Unit])))
                      st -> fa

                    case st @ AllocatedClientState.Released() =>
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