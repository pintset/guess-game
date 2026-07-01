package game.number.distributed.server

import cats.FlatMap
import cats.data.StateT
import cats.effect.{Async, IO, IOApp, Sync}
import cats.mtl.Stateful
import com.comcast.ip4s.IpLiteralSyntax
import org.http4s.ember.server.EmberServerBuilder
import org.http4s.implicits.http4sKleisliResponseSyntaxOptionT
import cats.implicits._
import engine.core.domain
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core.GamePlay.GamePlayState
import engine.service.core.GameSession.GameSessionState
import engine.service.core.GameSettings
import game.number.distributed.server.Http.GameAppQueues
import game.number.distributed.server.service.{GameAppBuilder, GameSettings, HttpServerGameApp, ServerGameAppBuilder, ServerGuessGameApp, StatefulRef}
import game.number.standalone.app.Configuration.{DefaultGameService, DefaultGameWithFeedbackService}
import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
import game.number.standalone.service.{NumberGameGuessAnalyzer, NumberGameSecretGenerator}
import org.http4s.HttpApp
import org.http4s.circe.CirceEntityCodec._
import io.circe.generic.auto._

object ServerApp extends IOApp.Simple {
//  def httpApp[F[_]: Async: Stateful[*[_], GameSessionState[GameAppQueues[F, Int, domain.GuessResult[Int]]]]]: HttpApp[F] =
//    Http.make.orNotFound
//
//  def program[F[_]: Async]: F[Nothing] =
//    StatefulRef.of[F, GameSessionState[GameAppQueues[F, Int, domain.GuessResult[Int]]]](GameSessionState.empty)
//      .flatMap[Nothing] { implicit stateful =>
//        EmberServerBuilder
//          .default[F]
//          .withHost(host"localhost")
//          .withPort(port"9001")
//          .withMaxConnections(1000)
//          .withHttpApp(httpApp[F])
//          // .withHttpWebSocketApp(httpApp(gameServer))
//          .build
//          .useForever
//      }

  type NumberGameState[F[_]] = GameSessionState[GameAppQueues[F, Int, GuessResultWithFeedback[domain.GuessResult[Int],Option[GuessNumberGameFeedback]]]]

  def httpApp[F[_]: Async: Stateful[*[_], NumberGameState[F]]]: HttpApp[F] = {
    val serviceBuilder = (settings: GuessNumberGameSettings) => {
      val gameSettings: GameSettings[StateT[F, GamePlayState[Int], *], GuessNumberGameSettings] = GameSettings.make(settings)
      val gameService = DefaultGameService.make[StateT[F, GamePlayState[Int], *], GuessNumberGameSettings, Int](gameSettings, NumberGameSecretGenerator.make)
      DefaultGameWithFeedbackService.make(gameService, NumberGameGuessAnalyzer.make)
    }

    val appBuilder = ServerGameAppBuilder.make(serviceBuilder)
    Http.make(appBuilder).orNotFound
  }

  def program[F[_]: Async]: F[Nothing] =
    StatefulRef.of[F, NumberGameState[F]](GameSessionState.empty)
      .flatMap[Nothing] { implicit stateful =>
        EmberServerBuilder
          .default[F]
          .withHost(host"localhost")
          .withPort(port"9001")
          .withMaxConnections(1000)
          .withHttpApp(httpApp[F])
          // .withHttpWebSocketApp(httpApp(gameServer))
          .build
          .useForever
      }

  def run: IO[Unit] =
    program[IO]
}
