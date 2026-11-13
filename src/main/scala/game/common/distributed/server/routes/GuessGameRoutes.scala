package game.common.distributed.server.routes

import cats.effect.{Async, Resource}
import cats.implicits.{catsSyntaxFlatMapOps, toSemigroupKOps}
import engine.core.domain.{GameStatus, ValidationFailure}
import engine.core.services.GameService
import game.common.distributed.dto.{ErrorResponse, ErrorResponseWithStatus}
import game.common.distributed.server.services.GuardedGuessGameApi.GuessGameApiOps
import game.common.distributed.server.services.{GuardedGuessGameApi, ServerGuessGameApi}
import game.common.distributed.codecs.circe._
import io.circe.syntax.EncoderOps
import io.circe.{Decoder, Encoder}
import org.http4s.{HttpRoutes, Status}
import org.http4s.circe.CirceEntityCodec._
import org.http4s.dsl.Http4sDsl
import org.http4s.server.websocket.WebSocketBuilder2

object GuessGameRoutes {
  // TODO
  // Сделать какой-то обработчик на самом верхнем уровне — fatal error (на уровне приложения, если вообще ничего не отловили). Но у меня нет логов
  def make[F[_]: Async, S: Decoder, G: Decoder, R: Encoder: GameStatus](
    gameService: GameService[F, S, G, R]
  ): Resource[F, WebSocketBuilder2[F] => HttpRoutes[F]] =
    ServerGuessGameApi.make[F, S, G, R](gameService) >>= { guessGameApi =>
      Resource.eval(guessGameApi.guarded).map { guessGameApi =>
        val dsl = new Http4sDsl[F] {}
        import dsl._

        val httpRoutes: HttpRoutes[F] = HttpGuessGameApiRoutes.make(guessGameApi) {
          case err @ ValidationFailure(_) =>
            BadRequest(ErrorResponse.from(err))
          case err @ ServerGuessGameApi.Error.GameNotFound(_) =>
            NotFound(ErrorResponse.from(err))
          case err @ GuardedGuessGameApi.Error.ConcurrentGuessRequest =>
            Conflict(ErrorResponse.from(err))
          case err @ ServerGuessGameApi.Error.ServerIsFull =>
            ServiceUnavailable(ErrorResponse.from(err))
        }

//        val wsRoutes: WebSocketBuilder2[F] => HttpRoutes[F] = builder => WsGuessGameApiRoutes.make(guessGameApi, builder) {
//          case err@(
//            ValidationFailure(_)
//            | ServerGuessGameApi.Error.GameNotFound(_)
//            | GuardedGuessGameApi.Error.ConcurrentGuessRequest
//            | ServerGuessGameApi.Error.ServerIsFull
//            ) => ErrorResponse.from(err).asJson.toString
//        }

        val wsRoutes: WebSocketBuilder2[F] => HttpRoutes[F] = builder => WsGuessGameApiRoutes.make(guessGameApi, builder) { err =>
          val errorResponse = err match {
            case err @ ValidationFailure(_) =>
              ErrorResponseWithStatus.from(err, Status.BadRequest)
            case err @ ServerGuessGameApi.Error.GameNotFound(_) =>
              ErrorResponseWithStatus.from(err, Status.NotFound)
            case err @ GuardedGuessGameApi.Error.ConcurrentGuessRequest =>
              ErrorResponseWithStatus.from(err, Status.Conflict)
            case err @ ServerGuessGameApi.Error.ServerIsFull =>
              ErrorResponseWithStatus.from(err, Status.ServiceUnavailable)
          }

          errorResponse.asJson.toString
        }

        builder => httpRoutes <+> wsRoutes(builder)
      }
    }
}