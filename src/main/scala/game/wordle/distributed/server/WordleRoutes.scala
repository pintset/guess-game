package game.wordle.distributed.server

import cats.effect.Concurrent
import org.http4s.HttpRoutes
import org.http4s.dsl.Http4sDsl
import org.http4s.circe.CirceEntityCodec._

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