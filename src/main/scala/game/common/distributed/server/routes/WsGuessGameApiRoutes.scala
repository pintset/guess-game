package game.common.distributed.server.routes

import cats.Applicative
import cats.effect.Concurrent
import cats.implicits.{catsSyntaxApplicativeByName, catsSyntaxApplicativeError, catsSyntaxApplicativeId, toFlatMapOps, toFunctorOps}
import fs2.{Pipe, Stream}
import game.common.distributed.codecs.circe._
import game.common.distributed.dto.{ErrorResponse, GameId, Message}
import game.common.distributed.services.GuessGameApi
import io.circe.parser.decode
import io.circe.syntax.EncoderOps
import io.circe.{Decoder, Encoder}
import org.http4s.HttpRoutes
import org.http4s.dsl.Http4sDsl
import org.http4s.server.websocket.WebSocketBuilder2
import org.http4s.websocket.WebSocketFrame
import cats.syntax.either._
import engine.core.domain.GameStatus
import engine.core.domain.result.GuessResult.GuessResultOps
import fs2.concurrent.SignallingRef
import scodec.bits.ByteVector

object WsGuessGameApiRoutes {
  def make[F[_]: Concurrent, S: Decoder, G: Decoder, R: Encoder: GameStatus](
    guessGameApi: GuessGameApi[F, S, G, R],
    wsBuilder: WebSocketBuilder2[F])(
    errorHandler: PartialFunction[Throwable, String]
  ): HttpRoutes[F] = {
    val dsl = new Http4sDsl[F] {}
    import dsl._

    HttpRoutes.of[F] {
      case GET -> Root =>
        // TODO Rewrite as Streams outputs. It should respond with element first and then set SignalRef (two stream elements)
        val handlerPipe: Pipe[F, WebSocketFrame, WebSocketFrame] = in =>
          Stream.eval(SignallingRef[F, Boolean](false)).flatMap { finished =>
            in.evalMap {
              case WebSocketFrame.Text(message, _) =>
                decode[Message[S, G]](message)
                  .fold(err => ErrorResponse(err.getMessage).asJson.pure[F].flatTap(_ => finished.set(true)), {
                    case Right(req) =>
                      guessGameApi.guess(GameId(req.gameId), req.guess).flatMap { res =>
                        res.asJson.pure[F].flatTap { _ =>
                          finished.set(true).whenA(res.gameIsFinished)
                        }
                      }
                    case Left(settings) =>
                      guessGameApi.startGame(settings).map(_.asJson)
                  })
                  .map(_.toString)
                  .handleError(errorHandler)
                  .map {
                    WebSocketFrame.Text(_)
                  }
            }.interruptWhen(finished)
          }
          .handleErrorWith {
            case _: java.util.concurrent.TimeoutException =>
              fs2.Stream.empty
          }

//          _.flatMap {
//            case WebSocketFrame.Text(message, _) =>
//              decode[Message[S, G]](message)
//                .fold(err => Stream[F, WebSocketFrame](WebSocketFrame.Text(ErrorResponse(err.getMessage).asJson.toString)), {
//                  case Right(req) =>
//                    for {
//                      guessResult <- Stream.eval(guessGameApi.guess(GameId(req.gameId), req.guess))
//                      stream <-
//                        if (guessResult.gameIsFinished)
//                          // Stream(WebSocketFrame.Text(guessResult.asJson.toString), WebSocketFrame.Close())
//                          Stream(WebSocketFrame.Text(guessResult.asJson.toString), WebSocketFrame.Close(1000).toOption.get)
//                        else
//                          Stream(WebSocketFrame.Text(guessResult.asJson.toString))
//                    } yield stream
//
//                  case Left(settings) =>
//                    Stream.eval(guessGameApi.startGame(settings))
//                      .flatMap(x => Stream(WebSocketFrame.Text(x.asJson.toString)))
//                })
//                // .handleError(errorHandler)
//
//            case _ =>
//              // Игнорируем Ping, Pong, Close и прочие служебные фреймы
//              Stream.empty
//           }
//          .handleErrorWith {
//            case _: java.util.concurrent.TimeoutException =>
//              // fs2.Stream.eval(Console[F].println(s"[Server] Timeout")).drain
//              fs2.Stream.empty
//          }

        // Создаем флаг-сигнал для управления жизненным циклом стрима этого клиента
//        Stream.eval(SignallingRef[F, Boolean](false)).flatMap { finished =>
//          in.flatMap {
//            case WebSocketFrame.Text(message, _) =>
//              decode[Message[S, G]](message) match {
//                case Left(err) =>
//                  Stream(WebSocketFrame.Text(ErrorResponse(err.getMessage).asJson.toString))
//
//                case Right(Left(settings)) =>
//                  Stream.eval(guessGameApi.startGame(settings))
//                    .flatMap(x => Stream(WebSocketFrame.Text(x.asJson.toString)))
//
//                case Right(Right(req)) =>
//                  Stream.eval(guessGameApi.guess(GameId(req.gameId), req.guess)).flatMap { guessResult =>
//                    val text = WebSocketFrame.Text(guessResult.asJson.toString)
//                    if (guessResult.gameIsFinished) {
//                      // 1. Отправляем текст победы/поражения
//                      // 2. В тот же момент взводим флаг finished в true
//                      Stream.eval(finished.set(true)).as(text)
//                    } else {
//                      Stream(text)
//                    }
//                  }
//              }
//            case _ =>
//              Stream.empty
//          }
//            // Как только флаг finished становится true, стрим мгновенно и чисто останавливается (EOF)
//            .interruptWhen(finished)
//        }
//        .handleErrorWith {
//          case _: java.util.concurrent.TimeoutException =>
//            fs2.Stream.empty
//        }

        wsBuilder.build(handlerPipe)
    }
  }
}