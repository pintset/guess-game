package game.common.distributed.client.services

import cats.effect.Async
import cats.effect.kernel.Resource
import cats.effect.std.Console
import cats.implicits.{toFlatMapOps, toFunctorOps}
import engine.core.services.GameService
import game.common.distributed.client.services.WsClientGuessGameApi.{WsClient, WsClientLowLevel}
import io.circe.{Decoder, Encoder}
import org.http4s.Uri
import org.http4s.client.websocket.WSConnectionHighLevel

//object WsClientGameService {
//  def make[F[_]: Async, S: Encoder, G: Encoder, R: Decoder](wsClientF: F[WSConnectionHighLevel[F]]): GameService[F, S, G, R] = {
//    val api = WsClientGuessGameApi.make[F, S, G, R](wsClientF)
//    ClientGameService.make(api)
//  }
//}

object WsClientGameService {
  def make[F[_]: Async: Console, S: Encoder, G: Encoder, R: Decoder](uri: Uri): Resource[F, GameService[F, S, G, R]] =
    WsClientLowLevel.make(uri)
      .map(WsClient.make(_).withRetries)
      .map(WsClientGuessGameApi.make[F, S, G, R])
      .map(ClientGameService.make(_))
}