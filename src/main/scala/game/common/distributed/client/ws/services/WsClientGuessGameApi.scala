package game.common.distributed.client.ws.services

import game.common.distributed.client.ws.WsClient
import game.common.distributed.codecs.circe._
import game.common.distributed.dto.{GameId, GuessRequest}
import game.common.distributed.services.GuessGameApi
import io.circe.{Decoder, Encoder}

// TODO Make separate ws client with expect. Try to combine Http and ws somehow
object WsClientGuessGameApi {
  def make[F[_], S: Encoder, G: Encoder, R: Decoder](client: WsClient[F]): GuessGameApi[F, S, G, R] =
    new GuessGameApi[F, S, G, R] {
      def startGame(settings: S): F[GameId] =
        client.expect[S, GameId](settings)

      def guess(gameId: GameId, guess: G): F[R] =
        client.expect[GuessRequest[G], R](GuessRequest(gameId.uuid, guess))
    }
}