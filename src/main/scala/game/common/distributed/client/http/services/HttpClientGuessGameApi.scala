package game.common.distributed.client.http.services

import game.common.distributed.client.http.HttpClient
import game.common.distributed.codecs.circe.{gameIdCodec, guessRequestEncoder}
import game.common.distributed.dto.{GameId, GuessRequest}
import game.common.distributed.services.GuessGameApi
import io.circe.{Decoder, Encoder}
import org.http4s.Method
import org.http4s.circe.CirceEntityCodec._
import org.http4s.client.dsl.Http4sClientDsl
import org.http4s.implicits.http4sLiteralsSyntax

object HttpClientGuessGameApi {
  def make[F[_], S: Encoder, G: Encoder, R: Decoder](client: HttpClient[F]): GuessGameApi[F, S, G, R] = {
    new GuessGameApi[F, S, G, R] with Http4sClientDsl[F] {
      def startGame(settings: S): F[GameId] =
        client.expect[GameId](Method.POST(settings, uri"start"))

      def guess(gameId: GameId, guess: G): F[R] =
        client.expect[R](Method.POST(GuessRequest(gameId.uuid, guess), uri"guess"))
    }
  }
}