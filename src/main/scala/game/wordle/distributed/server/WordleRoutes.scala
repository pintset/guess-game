package game.wordle.distributed.server

import cats.effect.Concurrent
import game.common.distributed.server.GuessGameApiRoutes.RequestDecoder
import game.wordle.distributed.dto.ValidationParamsRequest
import org.http4s.HttpRoutes
import org.http4s.dsl.Http4sDsl
import org.http4s.circe.CirceEntityCodec._
import game.wordle.services.ValidationParamsService

object WordleRoutes {
  def make[F[_]: Concurrent](supportedLanguages: Set[String]): HttpRoutes[F] = {
    val dsl = new Http4sDsl[F] {}
    import dsl._

    HttpRoutes.of[F] {
      case GET -> Root / "languages" =>
        Ok(supportedLanguages)
    }
  }
}

object WordleRoutesValidationParams {
  def make[F[_]: Concurrent](paramsService: ValidationParamsService[F]): HttpRoutes[F] = {
    val dsl = new Http4sDsl[F] {}
    import dsl._

    // TODO (Requires GameId Check then :))
    // Можно будет прикинуть наверное GameApiService какой-то расширенный.

    HttpRoutes.of[F] {
      case req @ POST -> Root / "guess" / "params" =>
        req.parse[ValidationParamsRequest] { req =>
          Ok(paramsService.getValidationParams(req.language))
        }
    }
  }
}