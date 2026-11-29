package game.common.distributed.server.routes

import cats.MonadThrow
import cats.effect._
import cats.implicits._
import game.common.distributed.codecs.circe.{errorResponseCodec, gameIdCodec, guessRequestDecoder}
import game.common.distributed.dto.{ErrorResponse, GameId, GuessRequest}
import game.common.distributed.services.GuessGameApi
import io.circe.{Decoder, Encoder}
import org.http4s.circe.CirceEntityCodec._
import org.http4s.circe.{JsonDecoder, toMessageSyntax}
import org.http4s.dsl.Http4sDsl
import org.http4s.{HttpRoutes, Request, Response}

object HttpGuessGameApiRoutes {
  implicit class RequestDecoder[F[_]: JsonDecoder: MonadThrow](req: Request[F]) extends Http4sDsl[F] {
    def parse[A: Decoder](processRequest: A => F[Response[F]]): F[Response[F]] =
      req.asJsonDecode[A].attempt.flatMap {
        case Right(parsedRequest) => processRequest(parsedRequest)
        case Left(e) =>
          Option(e.getCause) match {
            case Some(cause) => BadRequest(ErrorResponse(cause.getMessage))
            case _           => BadRequest(ErrorResponse("JSON parsing has failed. The reason is unknown."))
          }
      }
  }

  def make[F[_]: Concurrent, S: Decoder, G: Decoder, R: Encoder](
    guessGameApi: GuessGameApi[F, S, G, R])(
    errorHandler: PartialFunction[Throwable, F[Response[F]]]
  ): HttpRoutes[F] = {
    val dsl = new Http4sDsl[F] {}
    import dsl._

    HttpRoutes.of[F] {
      case req @ POST -> Root / "guess" =>
        req.parse[GuessRequest[G]] { req =>
          guessGameApi.guess(GameId(req.gameId), req.guess).flatMap(Ok(_))
            .handleErrorWith(errorHandler)
        }

      case req @ POST -> Root / "start" =>
        req.parse[S] { settings =>
          guessGameApi.startGame(settings).flatMap(Created(_))
            .handleErrorWith(errorHandler)
        }
    }
  }
}