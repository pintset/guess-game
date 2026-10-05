package game.common.distributed.server

import cats.MonoidK
import cats.data.{Kleisli, OptionT}
import cats.effect.{Async, Resource}
import com.comcast.ip4s.{Host, Port}
import org.http4s.ember.server.EmberServerBuilder
import org.http4s.implicits.http4sKleisliResponseSyntaxOptionT
import cats.implicits._
import engine.core.domain.GameStatus
import engine.core.services.GameService
import game.common.distributed.server.services.GuardedGuessGameApi.GuessGameApiOps
import game.common.distributed.server.services.ServerGuessGameApi
import io.circe.{Decoder, Encoder}
import org.http4s.HttpRoutes.liftF
import org.http4s.{HttpApp, HttpRoutes, Uri}
import org.http4s.server.Server

object GuessGameRoutes {
  def make[F[_]: Async, S: Decoder, G: Decoder, R: Encoder: GameStatus](
    gameService: GameService[F, S, G, R]
  ): Resource[F, HttpRoutes[F]] =
    ServerGuessGameApi.make[F, S, G, R](gameService) >>= { guessGameApi =>
      Resource
        .eval(guessGameApi.guarded)
        .map(GuessGameApiRoutes.make(_))
    }
}

//object HttpApp {
//  def make[F[_]: Async, S: Decoder, G: Decoder, R: Encoder: GameStatus](
//    gameService: GameService[F, S, G, R]
//  ): Resource[F, HttpApp[F]] =
//    ServerGuessGameApi.make[F, S, G, R](gameService) >>= { guessGameApi =>
//      Resource.eval(guessGameApi.guarded).map { guessGameApi =>
//        GuessGameApiRoutes.make(guessGameApi).orNotFound
//      }
//    }
//}

object Server {
  def mkEmber[F[_]: Async](
    uri: Uri,
    httpRoutes: HttpRoutes[F]
  ): Resource[F, Server] =
    EmberServerBuilder
      .default[F]
      .withHost(uri.host.flatMap(h => Host.fromString(h.value)).get)
      .withPort(uri.port.flatMap(p => Port.fromInt(p)).get)
      .withMaxConnections(1000)
      .withHttpApp(httpRoutes.orNotFound)
      // .withHttpWebSocketApp(httpApp(gameServer))
      .build

  def make[F[_]: Async, S: Decoder, G: Decoder, R: Encoder: GameStatus](
    uri: Uri,
    gameService: GameService[F, S, G, R],
    optionalRoutes: HttpRoutes[F]
  ): Resource[F, Server] =
    GuessGameRoutes.make(gameService).flatMap { gameRoutes => mkEmber(uri, gameRoutes <+> optionalRoutes) }

  def make[F[_]: Async, S: Decoder, G: Decoder, R: Encoder: GameStatus](
    uri: Uri,
    gameService: GameService[F, S, G, R]
  ): Resource[F, Server] =
    make(uri, gameService, HttpRoutes.empty[F])
}