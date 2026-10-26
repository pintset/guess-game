package game.common.distributed.client.services

import cats.implicits.{catsSyntaxApplyOps, toFunctorOps}
import game.common.distributed.codecs.circe.gameIdCodec
import game.common.distributed.dto.{GameId, GuessRequest, Message}
import game.common.distributed.services.GuessGameApi
import io.circe.syntax.EncoderOps
import io.circe.{Decoder, Encoder}
import io.circe.parser.decode
import org.http4s.Uri
import org.http4s.client.websocket.{WSConnectionHighLevel, WSFrame, WSRequest}
import game.common.distributed.codecs.circe._
import cats.effect.{Async, Resource, Sync}
import cats.syntax.flatMap._
import engine.core.services
import game.common.distributed.server.GuessGameApiRoutes.ErrorResponse
import org.http4s.jdkhttpclient.JdkWSClient

// TODO Make separate ws client with expect. Try to combine Http and ws somehow
object WsClientGuessGameApi {
  def make[F[_]: Sync, S: Encoder, G: Encoder, R: Decoder](client: WSConnectionHighLevel[F]): GuessGameApi[F, S, G, R] = {
    def expect[Response: Decoder](message: Message[S, G]): F[Response] =
      client.send(WSFrame.Text(message.asJson.toString)) *>
        client.receiveStream.collectFirst { case WSFrame.Text(s, _) => s }.compile.string
          .map { input =>
            decode[Response](input).left.map { err =>
              // TODO Review this code
              decode[ErrorResponse](input).fold(_ => err, re => new Error(re.error))
            }
          }
          .flatMap(Sync[F].fromEither)

    new GuessGameApi[F, S, G, R] {
      def startGame(settings: S): F[GameId] =
        expect[GameId](Left(settings))

      def guess(gameId: GameId, guess: G): F[R] =
        expect[R](Right(GuessRequest(gameId.uuid, guess)))
    }
  }

//  def resource[F[_]: Async, S: Encoder, G: Encoder, R: Decoder](host: Uri): Resource[F, services.GameService[F, S, G, R]] =
//    Resource.eval(Sync[F].delay(java.net.http.HttpClient.newHttpClient()))
//      .flatMap {
//        JdkWSClient[F](_).connectHighLevel(WSRequest(host))
//          .map(make[F, S, G, R])
//          .map(ClientGameService.make)
//      }
}