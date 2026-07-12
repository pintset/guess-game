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
import engine.core.domain
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core.GamePlay.GamePlayState
import engine.service.core.GameSession.GameSessionState
import engine.service.core.{GameContext, GamePlay, GameService, GameServiceWithContext, GameSettings}
import game.number.distributed.server.service.{GameAppBuilder, GameSettings, HttpServerGameApp, ServerGameAppBuilder, ServerGameService, ServerGuessGameApp, StatefulRef}
import game.number.standalone.app.Configuration.{DefaultGameService, DefaultGameWithFeedbackService}
import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
import game.number.standalone.service.{NumberGameGuessAnalyzer, NumberGameSecretGenerator}
import org.http4s.HttpApp
import org.http4s.circe.CirceEntityCodec._
import io.circe.generic.auto._

object ServerApp extends IOApp.Simple {
  type ServerState[F[_]] = Stateful[F, GameSessionState[GamePlay[F, Int, GuessResultWithFeedback[domain.GuessResult[Int], Option[GuessNumberGameFeedback]]]]]

  object Test {
    def createService[F[_]: Async: Stateful[*[_], GamePlayState[Int]]](settings: GuessNumberGameSettings): GameService[F, Int, GuessResultWithFeedback[domain.GuessResult[Int], Option[GuessNumberGameFeedback]]] = {
      val gameSettings = GameSettings.make[F, GuessNumberGameSettings](settings)
      val gameService = DefaultGameService.make(gameSettings, NumberGameSecretGenerator.make)
      DefaultGameWithFeedbackService.make(gameService, NumberGameGuessAnalyzer.make)
    }
  }

  def httpApp[F[_]: Async: ServerState]: HttpApp[F] = {
    val gameService =
      new ServerGameService[F, GuessNumberGameSettings, Int, GuessResultWithFeedback[domain.GuessResult[Int], Option[GuessNumberGameFeedback]]] {
        def createGame(settings: GuessNumberGameSettings): F[GamePlay[F, Int, GuessResultWithFeedback[domain.GuessResult[Int], Option[GuessNumberGameFeedback]]]] =
          StatefulRef.of[F, GamePlayState[Int]](GamePlayState.initial).flatMap { implicit gamePlayStateful =>
            val gameSettings = GameSettings.make[F, GuessNumberGameSettings](settings)
            val gameService = DefaultGameService.make(gameSettings, NumberGameSecretGenerator.make)
            val gameWithFeedbackService = DefaultGameWithFeedbackService.make(gameService, NumberGameGuessAnalyzer.make)
            gameWithFeedbackService.createGame
          }
      }

    Http.make(gameService).orNotFound
  }

  def program[F[_]: Async]: F[Nothing] =
    StatefulRef.of[F, GameSessionState[GamePlay[F, Int, GuessResultWithFeedback[domain.GuessResult[Int], Option[GuessNumberGameFeedback]]]]](GameSessionState.empty)
      .flatMap[Nothing] { implicit stateful =>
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
