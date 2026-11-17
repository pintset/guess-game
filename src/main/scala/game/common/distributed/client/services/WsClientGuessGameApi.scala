package game.common.distributed.client.services

import cats.Applicative
import cats.data.OptionT
import cats.implicits.{catsSyntaxApplicativeError, catsSyntaxApplicativeId, catsSyntaxApplyOps, toFunctorOps}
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

import java.net.http
import scala.concurrent.duration.DurationInt


// TODO Make separate ws client with expect. Try to combine Http and ws somehow
object WsClientGuessGameApi {
//  trait AllocatedClient[F[_]] {
//    def get: F[(WSConnectionHighLevel[F], F[Unit])]
//  }
//
//  sealed trait AllocatedClientState[F[_]]
//  object AllocatedClientState {
//    case class Empty[F[_]]() extends AllocatedClientState[F]
//    case class Current[F[_]](allocatedClient: (WSConnectionHighLevel[F], F[Unit])) extends AllocatedClientState[F]
//    case class Creating[F[_]](deferred: Deferred[F, (WSConnectionHighLevel[F], F[Unit])]) extends AllocatedClientState[F]
//  } // Connecting? Disconnected?
//
//  // No cancellation support for now. When cancelling
//  // 1. Connection have to be gracefully closed (CLOSE sent CLOSE received)
//  // 2. That will stop receive loop
//  object AllocatedClient {
//    def make[F[_]: Ref.Make: Async: Console](clientBuilder: Resource[F, WSConnectionHighLevel[F]], queue: Queue[F, String]): F[AllocatedClient[F]] = {
//      def receiveLoop(client: WSConnectionHighLevel[F], queue: Queue[F, String]) = {
//        def loop: F[Unit] =
//          client.receive.flatMap {
//            case Some(WSFrame.Text(message, _)) => queue.offer(message) >> loop
//            case None => Sync[F].unit
//          }
//
//        loop >> Console[F].println("Received CLOSED")
//      }
//
//      def receivingProcess(allocatedClientState: Ref[F, AllocatedClientState[F]], deferred:  Deferred[F, (WSConnectionHighLevel[F], F[Unit])], queue: Queue[F, String]): F[Unit] = {
//        for {
//          allocatedClient <- clientBuilder.allocated
//          _ <- allocatedClientState.set(AllocatedClientState.Current(allocatedClient))
//          _ <- deferred.complete(allocatedClient)
//          _ <- Console[F].println("Deferred completed")
//          (client, dispose) = allocatedClient
//          _ <- receiveLoop(client, queue)
//          _ <- Console[F].println("Receiving STOPPED")
//          _ <- allocatedClientState.set(AllocatedClientState.Empty())
//          _ <- dispose
//          _ <- Console[F].println("Client Disposed")
//        } yield ()
//      }
//
//      Ref.of[F, AllocatedClientState[F]](AllocatedClientState.Empty[F]()).map { stateRef =>
//        new AllocatedClient[F] {
//          def get: F[(WSConnectionHighLevel[F], F[Unit])] =
//            Deferred[F, (WSConnectionHighLevel[F], F[Unit])].flatMap { newDeferred =>
//              stateRef.modify {
//                case AllocatedClientState.Empty() => (AllocatedClientState.Creating(newDeferred), receivingProcess(stateRef, newDeferred, queue).start >> newDeferred.get)
//                case st@AllocatedClientState.Creating(deferred) => (st, deferred.get)
//                case st@AllocatedClientState.Current(allocatedClient) => (st, allocatedClient.pure[F])
//              }.flatten
//            }
//        }
//      }
//    }
//  }

  trait AllocatedClient[F[_]] {
    def get: F[WSConnectionHighLevel[F]]
  }

  sealed trait AllocatedClientState[F[_]]
  object AllocatedClientState {
    case class Empty[F[_]]() extends AllocatedClientState[F]
    case class Current[F[_]](client: WSConnectionHighLevel[F]) extends AllocatedClientState[F]
    case class Creating[F[_]](deferred: Deferred[F, Either[Throwable, WSConnectionHighLevel[F]]]) extends AllocatedClientState[F]
  } // Connecting? Disconnected?

  // No cancellation support for now. When cancelling
  // 1. Connection have to be gracefully closed (CLOSE sent CLOSE received)
  // 2. That will stop receive loop
  object AllocatedClient {
    def make[F[_]: Ref.Make: Async: Console](clientBuilder: Resource[F, WSConnectionHighLevel[F]], queue: Queue[F, String]): Resource[F, AllocatedClient[F]] = {
      def receiveLoop(client: WSConnectionHighLevel[F], queue: Queue[F, String]) = {
        def loop: F[Unit] =
          client.receive.flatMap {
            case Some(WSFrame.Text(message, _)) => queue.offer(message) *> loop
            case _ => Applicative[F].unit
          }

        loop *> Console[F].println("Received CLOSED")
      }

      // In order to release resource, we need for this to finish
      def receivingProcess(allocatedClientState: Ref[F, AllocatedClientState[F]], deferred:  Deferred[F, Either[Throwable, WSConnectionHighLevel[F]]], queue: Queue[F, String]): F[Unit] =
        clientBuilder
          // .onFinalizeCase(ResourceDebug.onFinalize[F]("ReceivingProcess")(_) >> allocatedClientState.set(AllocatedClientState.Empty()))
          .onFinalizeCase(ResourceDebug.onFinalize[F]("ReceivingProcess")(_))
          .use { client =>
            val createClient =
              allocatedClientState.set(AllocatedClientState.Current(client)) *>
                deferred.complete(Right(client)) *>
                Console[F].println("Deferred completed")

            MonadCancel[F].uncancelable { poll =>
              createClient *> poll { receiveLoop(client, queue) *> Console[F].println("Receiving STOPPED") }
            }
          }
          .guaranteeCase {
            case Outcome.Succeeded(_) =>
              Applicative[F].unit
            case Outcome.Canceled() =>
              allocatedClientState.set(AllocatedClientState.Empty()) *>
                deferred.complete(Left(new java.util.concurrent.CancellationException)).void
            case Outcome.Errored(e) =>
              allocatedClientState.set(AllocatedClientState.Empty()) *>
                deferred.complete(Left(e)).void
          }
          .handleErrorWith {
            // Server disconnected (Incoming CLOSE because of timeout)
            case ex: java.lang.IllegalArgumentException if ex.getMessage == "statusCode" =>
              Console[F].println("Server disconnected (timeout)") *> Applicative[F].unit
          }

      Resource.makeCase {
        Ref.of[F, Option[Fiber[F, Throwable, Unit]]](None)
      } { case (fiberRef, exitCase) =>
        fiberRef.flatModify {
          case None => None -> Applicative[F].unit
          case Some(fiber) =>
            val waitOrCancelFiber = exitCase match {
              case ExitCase.Succeeded =>
                fiber.join.void
                  .timeout(1.minute) // Should not happen. Server proactively closes connection right after the last data frame (game finished)
                  .handleErrorWith { _ => fiber.cancel }
              case _ => fiber.cancel
            }
            None -> waitOrCancelFiber
        }
      }.evalMap { fiberRef =>
        Ref.of[F, AllocatedClientState[F]](AllocatedClientState.Empty[F]()).map { stateRef =>
          new AllocatedClient[F] {
            def get: F[WSConnectionHighLevel[F]] =
              Deferred[F, Either[Throwable, WSConnectionHighLevel[F]]].flatMap { newDeferred =>
                MonadCancel[F].uncancelable { poll =>
                  stateRef.flatModify {
                    case AllocatedClientState.Empty() =>
                      val spawnReceiver =
                        receivingProcess(stateRef, newDeferred, queue).start
                          .flatMap(fiber => fiberRef.set(Some(fiber))) *> poll(newDeferred.get)
                      AllocatedClientState.Creating(newDeferred) -> spawnReceiver
                    case st @ AllocatedClientState.Creating(deferred) =>
                      st -> poll(deferred.get)
                    case st @ AllocatedClientState.Current(allocatedClient) =>
                      st -> allocatedClient.asRight[Throwable].pure[F]
                  }.flatMap(_.liftTo[F])
                }
              }
          }
        }
      }.onFinalizeCase(ResourceDebug.onFinalize[F]("AllocatedClient"))
    }
  }

  def make[F[_]: Async: Console, S: Encoder, G: Encoder, R: Decoder](uri: Uri): Resource[F, GuessGameApi[F, S, G, R]] = {
    final case class WSClient(
      send: String => F[Unit],
      receive: F[String]
    )

    object WSClient {
      def make(clientBuilder: Resource[F, WSConnectionHighLevel[F]]): Resource[F, WSClient] =
        Resource.eval(Queue.unbounded[F, String]).flatMap { queue =>
          AllocatedClient.make(clientBuilder, queue).map { allocatedClient =>
            WSClient(
              message => allocatedClient.get.flatMap { client => client.send(WSFrame.Text(message)) },
              queue.take
            )
          }
        }.onFinalizeCase(ResourceDebug.onFinalize[F]("WSClient"))
    }

//    val clientBuilderF: Resource[F, Resource[F, WSConnectionHighLevel[F]]] =
//      Resource
//        // .eval(Sync[F].delay(java.net.http.HttpClient.newHttpClient()))
//        .fromAutoCloseable(Sync[F].delay(java.net.http.HttpClient.newHttpClient()))
//        .onFinalizeCase(ResourceDebug.onFinalize[F]("HttpClient"))
//        .memoize
//        .map { createHttpClient =>
//          createHttpClient.flatMap { httpClient =>
//            JdkWSClient[F](httpClient).connectHighLevel(WSRequest(uri))
//              .onFinalizeCase(ResourceDebug.onFinalize[F]("JdkWSClient"))
//          }
//        }

    val clientBuilderF: Resource[F, Resource[F, WSConnectionHighLevel[F]]] =
      Resource
        .fromAutoCloseable(Sync[F].delay(java.net.http.HttpClient.newHttpClient()))
        .onFinalizeCase(ResourceDebug.onFinalize[F]("HttpClient"))
        .map { httpClient =>
          JdkWSClient[F](httpClient).connectHighLevel(WSRequest(uri))
            .onFinalizeCase(ResourceDebug.onFinalize[F]("JdkWSClient"))
        }

    // Hangs while releasing HttpClient
//    val clientBuilder: Resource[F, WSConnectionHighLevel[F]] =
//      Resource
//        .fromAutoCloseable(Sync[F].delay(java.net.http.HttpClient.newHttpClient()))
//        .flatMap { JdkWSClient[F](_).connectHighLevel(WSRequest(uri)) }

    // Works
//    val clientBuilder: Resource[F, WSConnectionHighLevel[F]] =
//      Resource
//        .eval(Sync[F].delay(java.net.http.HttpClient.newHttpClient()))
//        .flatMap { JdkWSClient[F](_).connectHighLevel(WSRequest(uri)) }

    // Gemini
//    val clientBuilder: Resource[F, WSConnectionHighLevel[F]] =
//      Resource.make(
//        Sync[F].delay(java.net.http.HttpClient.newHttpClient())
//      ) { client =>
//        Sync[F].blocking(client.close())
//          .timeout(3.seconds)
//          .handleErrorWith { err =>
//            Console[F].println(s"[WARNING] HttpClient close timed out or failed: $err")
//          }
//      }.flatMap { httpClient =>
//        JdkWSClient[F](httpClient).connectHighLevel(WSRequest(uri))
//      }

    clientBuilderF.flatMap { clientBuilder =>
      WSClient.make(clientBuilder).map { client =>
        //      def expect[Response: Decoder](message: Message[S, G]): F[Response] = {
        //        def loop(attemptsLeft: Int): F[Response] = {
        //          for {
        //            persistedClient <-
        //              clientRef.get.flatMap {
        //                case Some(client) => client.pure[F]
        //                case None => WSClient.make(clientBuilder).flatTap(client => clientRef.set(Some(client)))
        //              }
        //
        //            client <-
        //              if (attemptsLeft < 5)
        //                Console[F].println("Creating new client started") >> persistedClient.dispose >> WSClient.make(clientBuilder).flatTap(client => clientRef.set(Some(client)))
        //              else
        //                persistedClient.pure[F]
        //
        //            // Нужно видимо здесь использовать race. Либо closed, либо None
        //            _ <- client.send(WSFrame.Text(message.asJson.toString))
        //
        //            response <- receiveQueue.take.flatMap {
        //              case Some(WSFrame.Text(input, _)) =>
        //                Sync[F].fromEither {
        //                  decode[Response](input).left.map { decodeErr =>
        //                    decode[ErrorResponse](input)
        //                      .fold(_ => decodeErr, errorResp => new Error(errorResp.error))
        //                  }
        //                }
        //              case None => loop(attemptsLeft - 1)
        //            }
        //          } yield response
        //        }
        //
        //        loop(5)
        //      }

        def expect[Response: Decoder](message: Message[S, G]): F[Response] = {
          def loop(attemptsLeft: Int): F[Response] = {
            for {
              _ <- client.send(message.asJson.toString)

              // Возможно нужно будет делать resend на стороне WSClient
              response <- client.receive.flatMap { input =>
                decode[Response](input).left.map { decodeErr =>
                  decode[ErrorResponseWithStatus](input)
                    .fold(_ => RemoteClient.Error.UnsupportedServerResponse(decodeErr.getMessage), errorResp =>
                      errorResp.statusCode match {
                        case Status.NotFound => RemoteClient.Error.ResourceNotFound
                        case _ => RemoteClient.Error.RequestServingFailed(s"${errorResp.statusCode}: ${errorResp.error}")
                      }
                    )
                }.liftTo[F]
              }
            } yield response
          }.adaptErr {
            case ex: java.net.ConnectException =>
              RemoteClient.Error.ServerUnavailable(ex.getMessage)
          }

          loop(5)
        }

        new GuessGameApi[F, S, G, R] {
          def startGame(settings: S): F[GameId] =
            expect[GameId](Left(settings))

          def guess(gameId: GameId, guess: G): F[R] =
            expect[R](Right(GuessRequest(gameId.uuid, guess)))
        }
      }
    }
  }
}