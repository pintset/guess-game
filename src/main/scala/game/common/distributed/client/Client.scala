package game.common.distributed.client

import cats.effect.{Async, Resource}
import game.common.distributed.client.services.ClientGuessGameApi
import game.common.distributed.services.GuessGameApi
import io.circe.{Decoder, Encoder}
import org.http4s.Uri
import org.http4s.ember.client.EmberClientBuilder

object Client {
  def make[F[_]: Async, S: Encoder, G: Encoder, R: Decoder](host: Uri): Resource[F, GuessGameApi[F, S, G, R]] =
    EmberClientBuilder.default[F].build
      // .map { org.http4s.client.middleware.Logger(logHeaders = false, logBody = true) }
      .map { client => ClientGuessGameApi.make(client, host) }
}