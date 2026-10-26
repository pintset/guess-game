package game.common.distributed.client.services

import cats.effect.Async
import engine.core.services.GameService
import io.circe.{Decoder, Encoder}
import org.http4s.client.websocket.WSConnectionHighLevel

object WsClientGameService {
  def make[F[_]: Async, S: Encoder, G: Encoder, R: Decoder](wsClient: WSConnectionHighLevel[F]): GameService[F, S, G, R] = {
    val api = WsClientGuessGameApi.make[F, S, G, R](wsClient)
    ClientGameService.make(api)
  }
}