package game.common.distributed.server

import cats.MonadThrow
import cats.effect._
import cats.implicits._
import engine.core.domain.ValidationFailure
import game.common.distributed.codecs.circe.gameIdCodec
import game.common.distributed.codecs.circe.guessRequestDecoder
import game.common.distributed.dto.{GameId, GuessRequest}
import game.common.distributed.server.services.{DtoServerGameService, GuardedGuessGameApi, ServerGuessGameApi}
import game.common.distributed.services.GuessGameApi
import io.circe.generic.semiauto.deriveCodec
import io.circe.{Codec, Decoder, Encoder}
import org.http4s.circe.CirceEntityCodec._
import org.http4s.circe.{JsonDecoder, toMessageSyntax}
import org.http4s.dsl.Http4sDsl
import org.http4s.{HttpRoutes, Request, Response}

object GuessGameApiRoutes {
  final case class ErrorResponse(error: String)
  object ErrorResponse {
    implicit val codec: Codec[ErrorResponse] = deriveCodec
  }

  implicit class RequestDecoder[F[_]: JsonDecoder: MonadThrow](req: Request[F]) extends Http4sDsl[F] {
    def parse[A: Decoder](processRequest: A => F[Response[F]]): F[Response[F]] =
      req.asJsonDecode[A].attempt.flatMap {
        case Right(parsedRequest) => processRequest(parsedRequest)
        case Left(e) =>
          Option(e.getCause) match {
            case Some(cause) => BadRequest(ErrorResponse(cause.getMessage))
            case _ => UnprocessableEntity()
          }
      }
  }

  def make[F[_]: Concurrent, S: Decoder, G: Decoder, R: Encoder](
    guessGameApi: GuessGameApi[F, S, G, R]
  ): HttpRoutes[F] = {
    val dsl = new Http4sDsl[F] {}
    import dsl._

    HttpRoutes.of[F] {
      case req @ POST -> Root / "guess" =>
        req.parse[GuessRequest[G]] { req =>
          guessGameApi.guess(GameId(req.gameId), req.guess)
            .flatMap(Ok(_))
            .handleErrorWith {
              case ValidationFailure(err) =>
                BadRequest(ErrorResponse(err))
              case ServerGuessGameApi.Error.GameNotFound(gameId) =>
                NotFound(ErrorResponse(s"Game with id ${gameId.uuid} does not exist."))
              case GuardedGuessGameApi.Error.ConcurrentGuessRequest =>
                Conflict(ErrorResponse("The previous guess processing is still in progress. Submit your guesses one at a time."))
            }
        }

      case req @ POST -> Root / "start" =>
        req.parse[S] { settings =>
          guessGameApi.startGame(settings)
            .flatMap(Created(_))
            .handleErrorWith {
              case ServerGuessGameApi.Error.ServerIsFull =>
                ServiceUnavailable(s"Max games capacity reached. Try again later.")
            }
        }
    }
  }
}