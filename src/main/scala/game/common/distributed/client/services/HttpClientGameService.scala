package game.common.distributed.client.services

import cats.effect.Concurrent
import engine.core.services.GameService
import game.common.GameType.Remote
import io.circe.{Decoder, Encoder}

object HttpClientGameService {
  def make[F[_]: Concurrent, S: Encoder, G: Encoder, R: Decoder](
    httpClient: HttpClient[F]
  ): GameService[F, S, G, R] = {
    val api = HttpClientGuessGameApi.make[F, S, G, R](httpClient)
    ClientGameService.make(api)
  }
}