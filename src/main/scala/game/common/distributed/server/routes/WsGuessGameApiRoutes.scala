package game.common.distributed.server.routes

import cats.effect.Concurrent
import cats.implicits.{catsSyntaxApplicativeError, catsSyntaxApplicativeId, toFunctorOps}
import fs2.Pipe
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

object WsGuessGameApiRoutes {
  def make[F[_]: Concurrent, S: Decoder, G: Decoder, R: Encoder](
    guessGameApi: GuessGameApi[F, S, G, R],
    wsBuilder: WebSocketBuilder2[F])(
    errorHandler: PartialFunction[Throwable, String]
  ): HttpRoutes[F] = {
    val dsl = new Http4sDsl[F] {}
    import dsl._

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
          .handleErrorWith {
            case _: java.util.concurrent.TimeoutException =>
              // fs2.Stream.eval(Console[F].println(s"[Server] Timeout")).drain
              fs2.Stream.empty
          }

        wsBuilder.build(handlerPipe)
    }
  }
}