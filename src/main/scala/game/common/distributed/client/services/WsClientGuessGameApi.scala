package game.common.distributed.client.services

import cats.{Applicative, MonadThrow}
import cats.data.OptionT
import cats.implicits.{catsSyntaxApplicativeByName, catsSyntaxApplicativeError, catsSyntaxApplicativeErrorId, catsSyntaxApplicativeId, catsSyntaxApplyOps, toFunctorOps}
import cats.syntax.either._
import game.common.distributed.codecs.circe.gameIdCodec
import game.common.distributed.dto.{ErrorResponse, ErrorResponseWithStatus, GameId, GuessRequest, Message}
import game.common.distributed.services.GuessGameApi
import io.circe.syntax.EncoderOps
import io.circe.{Decoder, Encoder}
import io.circe.parser.decode
import org.http4s.client.websocket.{WSConnectionHighLevel, WSDataFrame, WSFrame, WSRequest}
import game.common.distributed.codecs.circe._
import cats.effect.{Async, Concurrent, Deferred, Fiber, MonadCancel, Sync}
import cats.effect.implicits.{genConcurrentOps_, genSpawnOps, genTemporalOps, monadCancelOps, monadCancelOps_}
import cats.effect.kernel.Resource.{ExitCase, deferred}
import cats.effect.kernel.Resource.ExitCase.Succeeded
import cats.effect.kernel.{DeferredSource, Outcome, Ref, Resource}
import cats.effect.std.{Console, Queue, Supervisor}
import cats.syntax.flatMap._
import fs2.Stream
import fs2.concurrent.SignallingRef
import game.common.ResourceDebug
import game.common.distributed.client.RemoteClient
import game.common.distributed.client.services.WsClientGuessGameApi.AllocatedClientState.Creating
import org.http4s.{Status, Uri}
import org.http4s.implicits.http4sLiteralsSyntax
import org.http4s.jdkhttpclient.JdkWSClient
import retry.Sleep

import java.net.http
import scala.concurrent.duration.DurationInt


// TODO Make separate ws client with expect. Try to combine Http and ws somehow
object WsClientGuessGameApi {
  trait AllocatedClient[F[_]] {
    def get: F[WSConnectionHighLevel[F]]
  }

  sealed trait AllocatedClientState[F[_]]

  object AllocatedClientState {
    case class Empty[F[_]]() extends AllocatedClientState[F]
    case class Current[F[_]](client: WSConnectionHighLevel[F], fiberDeferred: Deferred[F, Fiber[F, Throwable, Unit]]) extends AllocatedClientState[F]
    case class Creating[F[_]](clientDeferred: Deferred[F, Either[Throwable, WSConnectionHighLevel[F]]], fiberDeferred: Deferred[F, Fiber[F, Throwable, Unit]]) extends AllocatedClientState[F]
    case class Released[F[_]]() extends AllocatedClientState[F]
  } // Connecting? Disconnected?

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
      def receivingProcess(allocatedClientState: Ref[F, AllocatedClientState[F]], deferred: Deferred[F, Either[Throwable, WSConnectionHighLevel[F]]], queue: Queue[F, String]): F[Unit] = {
        clientBuilder
          .onFinalizeCase(ResourceDebug.onFinalize[F]("ReceivingProcess")(_))
          .use { client =>
            allocatedClientState.flatModify {
              // Все кейсы раскрыть
              case st@AllocatedClientState.Released() =>
                st -> deferred.complete(Left(new java.util.concurrent.CancellationException)).as(false)
              case AllocatedClientState.Creating(_, fiberDeferred) =>
                AllocatedClientState.Current(client, fiberDeferred) -> (deferred.complete(Right(client)) *> Console[F].println("Deferred completed")).as(true)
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
            deferred.complete(Left(new java.util.concurrent.CancellationException)).void
          }.onError { e =>
            deferred.complete(Left(e)).void
          }
          .handleErrorWith {
            // Server disconnected (Incoming CLOSE because of timeout)
            case ex: java.lang.IllegalArgumentException if ex.getMessage == "statusCode" =>
              Console[F].println("Server disconnected (timeout)") *> Applicative[F].unit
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
          case AllocatedClientState.Creating(_, fiberDef) =>
            AllocatedClientState.Released[F]() -> cancelJoinFiber(fiberDef)
          case AllocatedClientState.Current(_, fiberDef) =>
            AllocatedClientState.Released[F]() -> cancelJoinFiber(fiberDef)
          case _ =>
            AllocatedClientState.Released[F]() -> ().pure[F]
        }
      }.map { stateRef =>
        new AllocatedClient[F] {
          def get: F[WSConnectionHighLevel[F]] =
            Deferred[F, Fiber[F, Throwable, Unit]].flatMap { newFiberDef =>
              Deferred[F, Either[Throwable, WSConnectionHighLevel[F]]].flatMap { newClientDef =>
                MonadCancel[F].uncancelable { poll =>
                  stateRef.flatModify {
                    case AllocatedClientState.Empty() =>
                      val spawnReceiver =
                        receivingProcess(stateRef, newClientDef, queue).start
                          .flatMap(newFiberDef.complete) *> poll(newClientDef.get)
                      AllocatedClientState.Creating(newClientDef, newFiberDef) -> spawnReceiver
                    case st@AllocatedClientState.Creating(clientDef, _) =>
                      st -> poll(clientDef.get)
                    case st@AllocatedClientState.Current(allocatedClient, _) =>
                      st -> allocatedClient.asRight[Throwable].pure[F]
                    case st@AllocatedClientState.Released() =>
                      st -> (new java.util.concurrent.CancellationException: Throwable).asLeft[WSConnectionHighLevel[F]].pure[F]
                  }.flatMap(_.liftTo[F])
                }
              }
            }
        }
      }.onFinalizeCase(ResourceDebug.onFinalize[F]("AllocatedClient"))
    }
  }

  trait WsClientLowLevel[F[_]] {
    def send(message: String): F[Unit]
    def receive: F[String]
  }

  object WsClientLowLevel {
    def make[F[_]: Async: Console](uri: Uri): Resource[F, WsClientLowLevel[F]] = {
      val clientBuilderF: Resource[F, Resource[F, WSConnectionHighLevel[F]]] =
        Resource
          .fromAutoCloseable(Sync[F].delay(java.net.http.HttpClient.newHttpClient()))
          .onFinalizeCase(ResourceDebug.onFinalize[F]("HttpClient"))
          .map { httpClient =>
            JdkWSClient[F](httpClient).connectHighLevel(WSRequest(uri))
              .onFinalizeCase(ResourceDebug.onFinalize[F]("JdkWSClient"))
          }

      clientBuilderF.flatMap { clientBuilder =>
        Resource.eval(Queue.unbounded[F, String]).flatMap { queue =>
          AllocatedClient.make(clientBuilder, queue).map { allocatedClient =>
            new WsClientLowLevel[F] {
              def send(message: String): F[Unit] =
                allocatedClient.get.flatMap { client => client.send(WSFrame.Text(message)) }

              def receive: F[String] =
                queue.take
            }
          }
        }.onFinalizeCase(ResourceDebug.onFinalize[F]("WSClient"))
      }
    }
  }

  trait WsClient[F[_]] {
    def expect[M: Encoder, R: Decoder](message: M): F[R]
  }

  object WsClient {
    def make[F[_]: Async](client: WsClientLowLevel[F]): WsClient[F] =
      new WsClient[F] {
        def expect[M: Encoder, R: Decoder](message: M): F[R] =
          (for {
            _ <- client.send(message.asJson.toString)

            // Возможно нужно будет делать resend на стороне WSClient
            response <- client.receive.flatMap { input =>
              decode[R](input).left.map { decodeErr =>
                decode[ErrorResponseWithStatus](input)
                  .fold(_ => RemoteClient.Error.UnsupportedServerResponse(decodeErr.getMessage), errorResp =>
                    errorResp.statusCode match {
                      case Status.NotFound => RemoteClient.Error.ResourceNotFound
                      case _ => RemoteClient.Error.RequestServingFailed(s"${errorResp.statusCode}: ${errorResp.error}")
                    }
                  )
              }.liftTo[F]
            }
          } yield response)
            .adaptErr {
              case ex: java.net.ConnectException =>
                RemoteClient.Error.ServerUnavailable(ex.getMessage)
            }
      }

    implicit class WsClientOps[F[_]](private val wsClient: WsClient[F]) extends AnyVal {
      def withRetries(implicit M: MonadThrow[F], S: Sleep[F]): WsClient[F] =
        new WsClient[F] {
          def expect[M: Encoder, R: Decoder](message: M): F[R] =
            RemoteClient.Retry.request(wsClient.expect[M, R](message))
        }
    }
  }

  def make[F[_], S: Encoder, G: Encoder, R: Decoder](client: WsClient[F]): GuessGameApi[F, S, G, R] =
    new GuessGameApi[F, S, G, R] {
      def startGame(settings: S): F[GameId] =
        client.expect[S, GameId](settings)

      def guess(gameId: GameId, guess: G): F[R] =
        client.expect[GuessRequest[G], R](GuessRequest(gameId.uuid, guess))
    }
}