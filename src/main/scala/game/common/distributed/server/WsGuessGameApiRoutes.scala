package game.common.distributed.server

import cats.effect.Concurrent
import cats.implicits.{catsSyntaxApplicativeError, catsSyntaxApplicativeErrorId, catsSyntaxApplicativeId, toFunctorOps, toTraverseOps}
import engine.core.domain.ValidationFailure
import fs2.Pipe
import game.common.distributed.dto.{GameId, Message}
import game.common.distributed.services.GuessGameApi
import io.circe.{Decoder, Encoder}
import io.circe.parser.decode
import org.http4s.HttpRoutes
import org.http4s.dsl.Http4sDsl
import org.http4s.server.websocket.WebSocketBuilder2
import org.http4s.websocket.WebSocketFrame
import game.common.distributed.codecs.circe._
import game.common.distributed.server.GuessGameApiRoutes.ErrorResponse
import game.common.distributed.server.services.{GuardedGuessGameApi, ServerGuessGameApi}
import io.circe.syntax.EncoderOps

object WsGuessGameApiRoutes {
  def make[F[_]: Concurrent, S: Decoder, G: Decoder, R: Encoder](
    guessGameApi: GuessGameApi[F, S, G, R],
    wsBuilder: WebSocketBuilder2[F])(
    errorHandler: PartialFunction[Throwable, String]
  ): HttpRoutes[F] = {
    val dsl = new Http4sDsl[F] {}
    import dsl._

//    def handleWith(fa: F[String]): F[String] =
//      fa.handleErrorWith { err =>
//        errorHandler.applyOrElse(err, (e: Throwable) => e.raiseError[F, String])
//      }

//    val partialFunction: PartialFunction[Throwable, String] = {
//      case err @ ValidationFailure(_) =>
//        ErrorResponse.from(err).asJson.toString
//      case err @ ServerGuessGameApi.Error.ServerIsFull =>
//        ErrorResponse.from(err).asJson.toString
//      case err @ ServerGuessGameApi.Error.GameNotFound(_) =>
//        ErrorResponse.from(err).asJson.toString
//      case err @ GuardedGuessGameApi.Error.ConcurrentGuessRequest =>
//        ErrorResponse.from(err).asJson.toString
//    }

    HttpRoutes.of[F] {
      case GET -> Root =>
        val handlerPipe: Pipe[F, WebSocketFrame, WebSocketFrame] =
          _.evalMap {
            case WebSocketFrame.Text(message, _) =>
              decode[Message[S, G]](message)
                .fold(err => ErrorResponse(err.getMessage).asJson.pure[F], {
                  case Right(req) =>
                    guessGameApi.guess(GameId(req.gameId), req.guess).map(_.asJson)
                  case Left(settings) =>
                    guessGameApi.startGame(settings).map(_.asJson)
                })
                .map(_.toString)
                .handleError(errorHandler)
                .map(WebSocketFrame.Text(_))
          }

        wsBuilder.build(handlerPipe)
    }
  }
}