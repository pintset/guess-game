package game.common.distributed.server

import cats.{Applicative, FlatMap, Monad}
import cats.data.{Kleisli, StateT}
import cats.effect.kernel.{Concurrent, Ref}
import cats.effect.{Async, IO, IOApp, Resource, Sync}
import cats.mtl.Stateful
import com.comcast.ip4s.IpLiteralSyntax
import org.http4s.ember.server.EmberServerBuilder
import org.http4s.implicits.http4sKleisliResponseSyntaxOptionT
import cats.implicits._
import engine.core.domain.{GameStatus, result}
import engine.core.services.{GamePlay, GameService, GameSettings}
import engine.feedback.domain.result.GuessResultWithFeedback
import engine.core.services.GamePlay.GamePlayState
import game.common.distributed.server.GuessGameApiRoutes
import game.common.distributed.server.service.GuardedGuessGameApi.GuessGameApiOps
import game.common.distributed.server.service.{GuardedGuessGameApi, ServerGuessGameApi}
import game.number.GuessNumberGame
import io.circe.{Decoder, Encoder}
import org.http4s.{HttpApp, Request, Response}
import org.http4s.server.Server

object Server {
  def httpApp[F[_]: Async, S: Decoder, G: Decoder, R: Encoder: GameStatus](
    gameService: GameService[F, S, G, R]
  ): Resource[F, HttpApp[F]] =
    ServerGuessGameApi.make[F, S, G, R](gameService) >>= { guessGameApi =>
      Resource.eval(guessGameApi.guarded).map { guessGameApi =>
        GuessGameApiRoutes.make(guessGameApi).orNotFound
      }
    }

  def server[F[_]: Async](httpAppResource: Resource[F, HttpApp[F]]): Resource[F, Server] =
    httpAppResource.flatMap { httpApp =>
      EmberServerBuilder
        .default[F]
        .withHost(host"localhost")
        .withPort(port"9001")
        .withMaxConnections(1000)
        .withHttpApp(httpApp)
        // .withHttpWebSocketApp(httpApp(gameServer))
        .build
    }

  def programResource[F[_]: Async, S: Decoder, G: Decoder, R: Encoder: GameStatus](gameService: GameService[F, S, G, R]): Resource[F, Server] =
    httpApp[F, S, G, R](gameService).flatMap { httpApp =>
      EmberServerBuilder
        .default[F]
        .withHost(host"localhost")
        .withPort(port"9001")
        .withMaxConnections(1000)
        .withHttpApp(httpApp)
        // .withHttpWebSocketApp(httpApp(gameServer))
        .build
    }

  //  def program[F[_]: Async, S: Decoder, G: Decoder, R: Encoder](gameService: GameService[F, S, G, R]): F[Nothing] =
  //    httpAppF[F, S, G, R](gameService).flatMap[Nothing] { httpApp =>
  //      EmberServerBuilder
  //        .default[F]
  //        .withHost(host"localhost")
  //        .withPort(port"9001")
  //        .withMaxConnections(1000)
  //        .withHttpApp(httpApp)
  //        // .withHttpWebSocketApp(httpApp(gameServer))
  //        .build
  //        .useForever
  //    }
}