package game.number.distributed.server

import cats.{Applicative, FlatMap, Monad}
import cats.data.{Kleisli, StateT}
import cats.effect.kernel.Ref
import cats.effect.{Async, IO, IOApp, Resource, Sync}
import cats.mtl.Stateful
import com.comcast.ip4s.IpLiteralSyntax
import org.http4s.ember.server.EmberServerBuilder
import org.http4s.implicits.http4sKleisliResponseSyntaxOptionT
import cats.implicits._
import engine.core.domain
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core.GamePlay.GamePlayState
import engine.service.core.GameSession.GameSessionState
import engine.service.core.{GamePlay, GameService, GameSettings, GameStatus}
import game.number.GuessNumberGame
import game.number.distributed.server.service.ServerGuessGameApi
import io.circe.{Decoder, Encoder}
import org.http4s.{HttpApp, Request, Response}
import org.http4s.server.Server
import game.number.distributed.game_specific_codecs._

object ServerApp extends IOApp.Simple {
  def httpApp[F[_]: Async, S: Decoder, G: Decoder, R: Encoder: GameStatus](gameService: GameService[F, S, G, R]): Resource[F, HttpApp[F]] =
    ServerGuessGameApi.make[F, S, G, R](gameService).flatMap { guessGameApi =>
      Resource.eval(ServerGuessGameApi.makeMonitored(guessGameApi)).map { guessGameApi =>
        Http.make(guessGameApi).orNotFound
      }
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

  def run: IO[Unit] =
    // program(GuessNumberGame.service[IO])
    // programResource(GuessNumberGame.service[IO]).flatMap { _.useForever }
    GuessNumberGame.serviceWithValidationF[IO]
      .map(service => programResource(service))
      .flatMap(_.useForever)
}