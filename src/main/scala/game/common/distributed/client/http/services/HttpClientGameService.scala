package game.common.distributed.client.http.services

import cats.effect.Concurrent
import engine.core.services.GameService
import game.common.distributed.client.common.services.ClientGameService
import game.common.distributed.client.http.HttpClient
import io.circe.{Decoder, Encoder}

object HttpClientGameService {
  def make[F[_]: Concurrent, S: Encoder, G: Encoder, R: Decoder](
    httpClient: HttpClient[F]
  ): GameService[F, S, G, R] = {
    val api = HttpClientGuessGameApi.make[F, S, G, R](httpClient)
    ClientGameService.make(api)
  }
}