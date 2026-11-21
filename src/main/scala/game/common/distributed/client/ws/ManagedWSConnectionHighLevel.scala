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

sealed trait ManagedClientState[F[_]]

object ManagedClientState {
  case class Empty[F[_]]() extends ManagedClientState[F]
  case class Current[F[_]](
    client: WSConnectionHighLevel[F],
    fiberDeferred: Deferred[F, Fiber[F, Throwable, Unit]],
    fiberErrorDeferred: Deferred[F, Throwable]
  ) extends ManagedClientState[F]
  case class Creating[F[_]](
    clientDeferred: Deferred[F, Either[Throwable, WSConnectionHighLevel[F]]],
    fiberDeferred: Deferred[F, Fiber[F, Throwable, Unit]],
    fiberErrorDeferred: Deferred[F, Throwable]
  ) extends ManagedClientState[F]
  case class Released[F[_]]() extends ManagedClientState[F]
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
      managedClientState: Ref[F, ManagedClientState[F]],
      clientDef: Deferred[F, Either[Throwable, WSConnectionHighLevel[F]]],
      fiberErrorDef: Deferred[F, Throwable],
      queue: Queue[F, String]
    ): F[Unit] = {
      clientBuilder
        .onFinalizeCase(ResourceDebug.onFinalize[F]("ReceivingProcess")(_))
        .use { client =>
          managedClientState.flatModify {
            // Все кейсы раскрыть
            case st @ ManagedClientState.Released() =>
              st -> clientDef.complete(Left(new java.util.concurrent.CancellationException)).as(false)
            case ManagedClientState.Creating(_, fiberDeferred, fiberErrorDeferred) =>
              ManagedClientState.Current(client, fiberDeferred, fiberErrorDeferred) -> (clientDef.complete(Right(client)) *> Console[F].println("Deferred completed")).as(true)
          }.flatMap { clientCreated =>
            if (clientCreated)
              receiveLoop(client, queue) *>
                managedClientState.update {
                  case ManagedClientState.Released() => ManagedClientState.Released()
                  case _ => ManagedClientState.Empty() } *>
                Console[F].println("Receiving STOPPED")
            else
              ().pure[F]
          }
        }
        // Acquisition failed
        // or receiveLoop failed. In case it was failed it's ok – fiber is shutting itself down
        .guarantee(managedClientState.update {
          case st @ ManagedClientState.Released() => st
          case _ => ManagedClientState.Empty()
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
      Ref.of[F, ManagedClientState[F]](ManagedClientState.Empty[F]())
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
        case ManagedClientState.Creating(_, fiberDef, _) =>
          ManagedClientState.Released[F]() -> cancelJoinFiber(fiberDef)
        case ManagedClientState.Current(_, fiberDef, _) =>
          ManagedClientState.Released[F]() -> cancelJoinFiber(fiberDef)
        case _ =>
          ManagedClientState.Released[F]() -> ().pure[F]
      }
    }.map { stateRef =>
      new ManagedWSConnectionHighLevel[F] {
        def get: F[(WSConnectionHighLevel[F], F[Unit])] =
          Deferred[F, Fiber[F, Throwable, Unit]].flatMap { newFiberDef =>
            Deferred[F, Either[Throwable, WSConnectionHighLevel[F]]].flatMap { newClientDef =>
              Deferred[F, Throwable].flatMap { newFiberErrorDef =>
                MonadCancel[F].uncancelable { poll =>
                  stateRef.flatModify {
                    case ManagedClientState.Empty() =>
                      val spawnReceiver =
                        receivingProcess(stateRef, newClientDef, newFiberErrorDef, queue).start
                          .flatMap(newFiberDef.complete) *> poll(newClientDef.get)
                          .map((_, newFiberErrorDef.get.flatMap(_.raiseError[F, Unit])))
                      ManagedClientState.Creating(newClientDef, newFiberDef, newFiberErrorDef) -> spawnReceiver

                    case st @ ManagedClientState.Creating(clientDef, _, fiberErrorDef) =>
                      st -> poll(clientDef.get).map((_, fiberErrorDef.get.flatMap(_.raiseError[F, Unit])))

                    case st @ ManagedClientState.Current(allocatedClient, _, fiberErrorDef) =>
                      val fa =
                        allocatedClient
                          .asRight[Throwable]
                          .pure[F]
                          .map((_, fiberErrorDef.get.flatMap(_.raiseError[F, Unit])))
                      st -> fa

                    case st @ ManagedClientState.Released() =>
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