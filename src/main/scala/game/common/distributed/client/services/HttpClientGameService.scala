package game.common.distributed.client.services

import cats.effect.{Async, Resource}
import engine.core.services.GameService
import game.common.distributed.client.Client
import io.circe.{Decoder, Encoder}
import org.http4s.Uri

object HttpClientGameService {
  def make[F[_]: Async, S: Encoder, G: Encoder, R: Decoder](uri: Uri): Resource[F, GameService[F, S, G, R]] =
    Client.make[F, S, G, R](uri)
      .map(ClientGameService.make[F, S, G, R])
}