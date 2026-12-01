package game.common.distributed.server

import cats.effect.{Async, Resource}
import com.comcast.ip4s.{Host, Port}
import org.http4s.ember.server.EmberServerBuilder
import org.http4s.implicits.http4sKleisliResponseSyntaxOptionT
import cats.implicits._
import engine.core.domain.GameStatus
import engine.core.services.GameService
import fs2.io.net.Network
import game.common.distributed.server.routes.GuessGameRoutes
import io.circe.{Decoder, Encoder}
import org.http4s.{HttpRoutes, Uri}
import org.http4s.server.Server
import org.http4s.server.websocket.WebSocketBuilder2

import scala.concurrent.duration.DurationInt

object Server {
  def mkEmber[F[_]: Async: Network](
    uri: Uri,
    httpRoutes: WebSocketBuilder2[F] => HttpRoutes[F]
  ): Resource[F, Server] =
    EmberServerBuilder
      .default[F]
      .withHost(uri.host.flatMap(h => Host.fromString(h.value)).get)
      .withPort(uri.port.flatMap(p => Port.fromInt(p)).get)
      .withMaxConnections(1000)
      .withHttpWebSocketApp(builder => httpRoutes(builder).orNotFound)
      .withShutdownTimeout(5.seconds)
      .build

  def make[F[_]: Async: Network, S: Decoder, G: Decoder, R: Encoder: GameStatus](
    uri: Uri,
    gameService: GameService[F, S, G, R],
    optionalRoutes: HttpRoutes[F]
  ): Resource[F, Server] =
    GuessGameRoutes.make(gameService)
      .flatMap { gameRoutes => mkEmber(uri, builder => gameRoutes(builder) <+> optionalRoutes) }

  def make[F[_]: Async: Network, S: Decoder, G: Decoder, R: Encoder: GameStatus](
    uri: Uri,
    gameService: GameService[F, S, G, R]
  ): Resource[F, Server] =
    make(uri, gameService, HttpRoutes.empty[F])
}