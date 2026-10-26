package game.wordle.distributed.server

import cats.effect.Concurrent
import game.common.distributed.server.routes.HttpGuessGameApiRoutes.RequestDecoder
import game.wordle.distributed.dto.WordPropertiesRequest
import org.http4s.HttpRoutes
import org.http4s.dsl.Http4sDsl
import org.http4s.circe.CirceEntityCodec._
import game.wordle.services.WordPropertiesService

object WordleRoutes {
  def make[F[_]: Concurrent](
    supportedLanguages: Set[String],
    wordPropertiesService: WordPropertiesService[F]
  ): HttpRoutes[F] = {
    val dsl = new Http4sDsl[F] {}
    import dsl._

    HttpRoutes.of[F] {
      case GET -> Root / "languages" =>
        Ok(supportedLanguages)

      case req @ POST -> Root / "guess" / "params" =>
        req.parse[WordPropertiesRequest] { req =>
          Ok(wordPropertiesService.getWordProperties(req.language))
        }
    }
  }
}