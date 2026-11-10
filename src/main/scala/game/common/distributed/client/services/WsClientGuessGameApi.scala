package game.common.distributed.client.services

import cats.implicits.{catsSyntaxApplicativeError, catsSyntaxApplicativeId, catsSyntaxApplyOps, toFunctorOps}
import game.common.distributed.codecs.circe.gameIdCodec
import game.common.distributed.dto.{ErrorResponse, GameId, GuessRequest, Message}
import game.common.distributed.services.GuessGameApi
import io.circe.syntax.EncoderOps
import io.circe.{Decoder, Encoder}
import io.circe.parser.decode
import org.http4s.client.websocket.{WSConnectionHighLevel, WSDataFrame, WSFrame, WSRequest}
import game.common.distributed.codecs.circe._
import cats.effect.{Async, Concurrent, Sync}
import cats.effect.implicits.{genConcurrentOps_, genSpawnOps, genTemporalOps}
import cats.effect.kernel.{DeferredSource, Ref, Resource}
import cats.effect.std.{Console, Queue}
import cats.syntax.flatMap._
import fs2.Stream
import fs2.concurrent.SignallingRef
import game.common.ResourceDebug
import org.http4s.Uri
import org.http4s.implicits.http4sLiteralsSyntax
import org.http4s.jdkhttpclient.JdkWSClient

import java.net.http
import scala.concurrent.duration.DurationInt

// TODO Make separate ws client with expect. Try to combine Http and ws somehow
object WsClientGuessGameApi {
  def make[F[_]: Async: Console, S: Encoder, G: Encoder, R: Decoder](uri: Uri) = {
    final case class WSClient(
      send: String => F[Unit],
      receive: F[String],
    )

    object WSClient {
      // Non-atomic draft
      // TODO Нужно переделать на Deferred. Потому что получается не атомарно
      def make(clientBuilder: Resource[F, WSConnectionHighLevel[F]]): Resource[F, WSClient] = {
        val allocatedClientOptRef: F[Ref[F, Option[(WSConnectionHighLevel[F], F[Unit])]]] =
          Ref.of(None)

        // Stops working when client is closed
        // TODO Параметры лучше передавать. А создание клиента и очереди сделать ниже.
        def receiveLoop(client: WSConnectionHighLevel[F], queue: Queue[F, String]) = {
          def loop: F[Unit] =
            client.receive.flatMap {
              case Some(WSFrame.Text(message, _)) => queue.offer(message) >> loop
              case None => Sync[F].unit
            }

          loop >> Console[F].println("Received CLOSED")
        }

        def receivingProcess(allocatedClientOptRef: Ref[F, Option[(WSConnectionHighLevel[F], F[Unit])]], queue: Queue[F, String]): F[Unit] = {
          def loop: F[Unit] =
            allocatedClientOptRef.get.flatMap {
              case Some((client, dispose)) =>
                receiveLoop(client, queue) >> dispose >> allocatedClientOptRef.set(None)

              case None =>
                Sync[F].unit
            }

          loop >> Console[F].println("Receiving STOPPED")
        }

//        Resource.eval(allocatedClientOptRef).flatMap { allocatedClientOptRef =>
//          Resource.eval(Queue.unbounded[F, String]).flatMap { queue =>
//            Resource.make(externalLoop(allocatedClientOptRef, queue).start)(Console[F].println(s"Terminating loop") >> _.cancel >> Console[F].println("Loop terminated") )
//              .flatMap { _ =>
//                Resource.make(Sync[F].unit) { _ => allocatedClientRef.get.flatMap { case (client, dispose) => dispose >> Console[F].println(s"Client $client disposed") >> Sync[F].sleep(2.seconds) } }
//                  .map { _  =>
//                    WSClient(
//                      message => allocatedClientRef.get.flatMap { case (client, dispose) => Console[F].println(s"Client: $client") >> client.send(WSFrame.Text(message)) },
//                      queue.take
//                    )
//                  }
//              }
//          }
//        }

        Resource.eval(Queue.unbounded[F, String]).flatMap { queue =>
          Resource.eval(allocatedClientOptRef).map { allocatedClientOptRef =>
            WSClient(
              message => allocatedClientOptRef.get
                .flatMap {
                  case Some((client, dispose)) =>
                    client.pure[F]

                  case None =>
                    clientBuilder.allocated
                      .flatTap(client => allocatedClientOptRef.set(Some(client)))
                      .flatTap { _ => receivingProcess(allocatedClientOptRef, queue).start }
                      .map { case (client, dispose) => client }
                  }.flatMap { client =>
                    client.send(WSFrame.Text(message))
                  },
              queue.take
            )
          }
        }
      }
    }

    val clientBuilder: Resource[F, WSConnectionHighLevel[F]] =
      Resource
        // .eval(Sync[F].delay(java.net.http.HttpClient.newHttpClient()))
        .fromAutoCloseable(Sync[F].delay(java.net.http.HttpClient.newHttpClient()))
        .memoize
        .flatMap { createHttpClient =>
          createHttpClient.flatMap { JdkWSClient[F](_).connectHighLevel(WSRequest(uri)) }
        }

//    val clientBuilder: Resource[F, WSConnectionHighLevel[F]] =
//      Resource
//        .eval(Sync[F].delay(java.net.http.HttpClient.newHttpClient()))
//        .flatMap { JdkWSClient[F](_).connectHighLevel(WSRequest(uri)) }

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
              Sync[F].fromEither {
                decode[Response](input).left.map { decodeErr =>
                  decode[ErrorResponse](input)
                    .fold(_ => decodeErr, errorResp => new Error(errorResp.error))
                }
              }
            }
          } yield response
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