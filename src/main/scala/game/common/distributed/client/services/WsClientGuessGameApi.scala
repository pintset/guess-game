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
import cats.effect.implicits.{genConcurrentOps_, genTemporalOps}
import cats.effect.kernel.{DeferredSource, Ref, Resource}
import cats.effect.std.{Console, Queue}
import cats.syntax.flatMap._
import fs2.Stream
import fs2.concurrent.SignallingRef
import org.http4s.Uri
import org.http4s.implicits.http4sLiteralsSyntax
import org.http4s.jdkhttpclient.JdkWSClient

import java.net.http
import scala.concurrent.duration.DurationInt

// TODO Make separate ws client with expect. Try to combine Http and ws somehow
//object WsClientGuessGameApi {
//  def make[F[_]: Sync, S: Encoder, G: Encoder, R: Decoder](clientF: F[WSConnectionHighLevel[F]]): GuessGameApi[F, S, G, R] = {
////    def expect[Response: Decoder](message: Message[S, G]): F[Response] =
////      clientF.flatMap { client =>
////        client.send(WSFrame.Text(message.asJson.toString)) *>
////          client.receiveStream.collectFirst { case WSFrame.Text(s, _) => s }.compile.string
////            .map { input =>
////              decode[Response](input).left.map { err =>
////                decode[ErrorResponse](input).fold(_ => err, re => new Error(re.error))
////              }
////            }
////            .flatMap(Sync[F].fromEither)
////      }
//
//    // У тебя тут на верхнем уровне не порождается никакой стрим вообще. У тебя есть стрим, который ты можешь получить
//    // от клиента (и получаешь). Что ты можешь попробовать сделать? Ты можешь попробовать написать Pull, который
//    // будет продьюсить клиенты изначально (т.е. отдавать некоторый клиент каждый раз для операции, когда происходит Pull)
//    // а потом внутри уже поднимать receiveStream.
//    // Вообще, как я понимаю, тут не совсем всё верно написано. По идее вот тут строку
//    // client.receiveStream.collectFirst { case WSFrame.Text(s, _) => s }.compile.string
//    // даже повторять не нужно
//    // Есть кстати client.receive просто
//    // Можно ещё попробовать описать всю эту процедуру как пайп.
//    // Где в стрим отправляются в src месиджи, а на выходе получаются ответы (Response)
//    // Сделать Pipe из expect
//    def expect[Response: Decoder](message: Message[S, G]): F[Response] = {
////      def retrieveMessage(client: WSConnectionHighLevel[F]): F[String] =
////        for {
////          _      <- client.send(WSFrame.Text(message.asJson.toString))
////          input  <- client.receiveStream.collectFirst { case WSFrame.Text(s, _) => s }.compile.string
////          finalInput <-
////            if (input == "") clientF.flatMap(retrieveMessage) else input.pure[F]
////        } yield finalInput
//
//      // Как я понимаю, этот стрим, он так сказать не висит постоянно. Он просто осуществляет единственное чтение
//      // после каждого сделанного запроса
//      val receiveF: F[String] =
//        clientF.flatMap(client => client.receiveStream.collectFirst { case WSFrame.Text(s, _) => s }.compile.string)
//
//      for {
//        client <- clientF
//        _      <- client.send(WSFrame.Text(message.asJson.toString))
//        input  <- receiveF
//
//        response <- Sync[F].fromEither {
//          decode[Response](input).left.map { decodeErr =>
//            decode[ErrorResponse](input)
//              .fold(_ => decodeErr, errorResp => new Error(errorResp.error))
//          }
//        }
//      } yield response
//    }
//
//    new GuessGameApi[F, S, G, R] {
//      def startGame(settings: S): F[GameId] =
//        expect[GameId](Left(settings))
//
//      def guess(gameId: GameId, guess: G): F[R] =
//        expect[R](Right(GuessRequest(gameId.uuid, guess)))
//    }
//  }

object WsClientGuessGameApi {
  def make[F[_]: Async: Console, S: Encoder, G: Encoder, R: Decoder](uri: Uri): Resource[F, GuessGameApi[F, S, G, R]] = {
    final case class WSClient(
      send: WSDataFrame => F[Unit],
      receive: F[String],
      dispose: F[Unit],
      onClose: DeferredSource[F, WSFrame.Close]
    )

    object WSClient {
      def make(clientBuilder: Resource[F, WSConnectionHighLevel[F]]): F[WSClient] =
        clientBuilder.allocated.map { case (wsClient, dispose) =>
          WSClient(
            frame => wsClient.send(frame),
            wsClient.receiveStream.collectFirst { case WSFrame.Text(s, _) => s }.compile.string,
            // Console[F].println("Disposing") >> dispose >> Console[F].println("Disposed")
            for {
              _ <- Console[F].println("1. Disposing started")

              // Проверяем, доходим ли мы вообще до вызова dispose
              _ <- Console[F].println("2. About to call original dispose")

              // Оборачиваем в timeout с логом внутри handleError
              _ <- dispose
              // res <- Sync[F].blocking(dispose).timeout(3.seconds).attempt

//              _ <- res match {
//                case Left(err) => Console[F].println(s"3. Timed out with error: $err")
//                case Right(_)  => Console[F].println("3. Original dispose finished successfully")
//              }

              _ <- Console[F].println("4. Disposed message reached")
            } yield (),
            wsClient.closeFrame
          )
        }
    }

    val clientBuilder: Resource[F, WSConnectionHighLevel[F]] =
      Resource
        .eval(Sync[F].delay(java.net.http.HttpClient.newHttpClient()))
        .memoize
        .flatMap { createHttpClient =>
          createHttpClient.flatMap { JdkWSClient[F](_).connectHighLevel(WSRequest(uri"ws://localhost:9001"))
          }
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

    // Нужно переделать на Deferred. Потому что получается не атомарно
    val resourceRef: Resource[F, Ref[F, WSClient]] = Resource.make {
      Ref.ofEffect(WSClient.make(clientBuilder)).flatTap { _ => Console[F].println("Created") }
    } { ref =>
      ref.get.flatMap { wsClient => wsClient.dispose }
    }

    resourceRef.map { clientRef =>
      def expect[Response: Decoder](message: Message[S, G]): F[Response] = {
        def loop(attemptsLeft: Int): F[Response] = {
          val op =
            for {
              persistedClient <- clientRef.get

              // You have to listen for close frame
              optClose <- persistedClient.onClose.tryGet

              client <-
                if (attemptsLeft < 5 || optClose.nonEmpty)
                  Console[F].println("Creating new client started") >> persistedClient.dispose >> WSClient.make(clientBuilder).flatTap(clientRef.set)
                else
                  persistedClient.pure[F]

              _ <- client.send(WSFrame.Text(message.asJson.toString))

              input <- client.receive
              response <- Sync[F].fromEither {
                decode[Response](input).left.map { decodeErr =>
                  decode[ErrorResponse](input)
                    .fold(_ => decodeErr, errorResp => new Error(errorResp.error))
                }
              }
            } yield response

          op.timeout(3.seconds).handleErrorWith(_ => loop(attemptsLeft - 1))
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

//  def resource[F[_]: Async, S: Encoder, G: Encoder, R: Decoder](host: Uri): Resource[F, services.GameService[F, S, G, R]] =
//    Resource.eval(Sync[F].delay(java.net.http.HttpClient.newHttpClient()))
//      .flatMap {
//        JdkWSClient[F](_).connectHighLevel(WSRequest(host))
//          .map(make[F, S, G, R])
//          .map(ClientGameService.make)
//      }
}