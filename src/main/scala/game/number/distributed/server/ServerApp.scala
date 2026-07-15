package game.number.distributed.server

import cats.{Applicative, FlatMap, Monad}
import cats.data.StateT
import cats.effect.kernel.Ref
import cats.effect.{Async, IO, IOApp, Sync}
import cats.mtl.Stateful
import com.comcast.ip4s.IpLiteralSyntax
import org.http4s.ember.server.EmberServerBuilder
import org.http4s.implicits.http4sKleisliResponseSyntaxOptionT
import cats.implicits._
import engine.core.{StatefulRef, domain}
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core.GamePlay.GamePlayState
import engine.service.core.GameSession.GameSessionState
import engine.service.core.{GamePlay, GameService, GameServiceWithContext, GameSettings}
import game.number.distributed.server.service.{GameSettings, NumberGameSecretGeneratorFactory, ServerGameServiceFactory, ServerGuessGameApp}
import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
import game.number.standalone.service.{NumberGameGuessAnalyzer, NumberGameSecretGenerator}
import org.http4s.HttpApp
import org.http4s.circe.CirceEntityCodec._
import io.circe.generic.auto._

object ServerApp extends IOApp.Simple {
  type ServerState[F[_]] = GameSessionState[GamePlay[F, Int, GuessResultWithFeedback[domain.GuessResult[Int], Option[GuessNumberGameFeedback]], GamePlayState[Int]]]

  def httpAppF[F[_]: Async]: F[HttpApp[F]] =
    StatefulRef.of[F, ServerState[F]](GameSessionState.empty).map { implicit serverState =>
      val secretGeneratorFactory = NumberGameSecretGeneratorFactory.make[F]
      val gameServiceFactory =
        ServerGameServiceFactory.make(secretGeneratorFactory, NumberGameGuessAnalyzer.make)

      Http.make(gameServiceFactory).orNotFound
    }

  def program[F[_]: Async]: F[Nothing] =
    httpAppF[F].flatMap[Nothing] { httpApp =>
      EmberServerBuilder
        .default[F]
        .withHost(host"localhost")
        .withPort(port"9001")
        .withMaxConnections(1000)
        .withHttpApp(httpApp)
        // .withHttpWebSocketApp(httpApp(gameServer))
        .build
        .useForever
    }

  def run: IO[Unit] =
    program[IO]
}
