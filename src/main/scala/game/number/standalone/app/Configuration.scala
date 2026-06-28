package game.number.standalone.app

import cats.{Eq, FlatMap, Monad, Show}
import cats.effect._
import cats.data.StateT
import cats.effect.std.Console
import cats.implicits.toShow
import cats.mtl.{Ask, Stateful}
import engine.core.domain.GuessResult
import engine.core.syntax.StatefulOps
import engine.core.{GameEngine, GameEngineWithContext, GuessGameApp, domain}
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core
import engine.service.core.GamePlay.GamePlayState
import engine.service.core.{GameContext, GameContextBuilder, GamePlay, GamePlayBuilder, GameSecretGenerator, GameSettings, GameStatus, GameTerminal, GuessParser}
import engine.service.core.GameSession.GameSessionState
import engine.service.feedback.GuessAnalyzer
import game.number.standalone.app.config.GameShowInstances
import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
import game.number.standalone.service.{NumberGameGuessAnalyzer, NumberGameSecretGenerator, NumberGameSettings}

object Configuration {
  object DefaultGameEngine {
    def make[F[_]: Stateful[*[_], GamePlayState[G]]: Sync, S, G: Eq](secretGenerator: GameSecretGenerator[F, S, G]): GameEngineWithContext[F, S, G, GuessResult[G], GameContext[G]] = new GameEngineWithContext[F, S, G, GuessResult[G], GameContext[G]] {
      val gameContextBuilder: GameContextBuilder[F, S, GameContext[G]] =
        GameContextBuilder.make(secretGenerator)

      val gamePlayBuilder: GamePlayBuilder[F, G, GuessResult[G], GameContext[G]] =
        core.GamePlayBuilder.make

      val gameStatus: GameStatus[GuessResult[G]] = new GameStatus[GuessResult[G]] {
        override def gameIsFinished(guessResult: GuessResult[G]): Boolean =
          guessResult.gameIsFinished
      }
    }
  }

  object DefaultGameWithFeedbackEngine {
    def make[F[_]: Stateful[*[_], GamePlayState[G]]: Monad, S, G, R, FB](gameEngine: GameEngineWithContext[F, S, G, R, GameContext[G]], guessAnalyzer: GuessAnalyzer[G, FB]): GameEngineWithContext[F, S, G, GuessResultWithFeedback[R, FB], GameContext[G]] = new GameEngineWithContext[F, S, G, GuessResultWithFeedback[R, FB], GameContext[G]] {
      val gameContextBuilder: GameContextBuilder[F, S, GameContext[G]] =
        gameEngine.gameContextBuilder

      val gamePlayBuilder: GamePlayBuilder[F, G, GuessResultWithFeedback[R, FB], GameContext[G]] = {
        implicit val gamePlayState: Ask[F, GamePlayState[G]] = Stateful[F, GamePlayState[G]].toAsk
        engine.service.feedback.GamePlayBuilder.make[F, G, R, FB](gameEngine.gamePlayBuilder, guessAnalyzer)
      }

      val gameStatus: GameStatus[GuessResultWithFeedback[R, FB]] = new GameStatus[GuessResultWithFeedback[R, FB]] {
        def gameIsFinished(guessResult: GuessResultWithFeedback[R, FB]): Boolean =
          gameEngine.gameStatus.gameIsFinished(guessResult.guessResult)
      }
    }
  }

  object ConsoleGuessGameApp {
    def make[F[_]: Console: FlatMap, S, G, R: Show](
      settings: GameSettings[F, S],
      m: GameEngine[F, S, G, R],
      guessParser: GuessParser[G]
    ) = new GuessGameApp[F] {
      type Settings = S
      type Guess = G
      type GuessResult = R

      val gameSettings: GameSettings[F, Settings] = settings
      val engine: GameEngine[F, Settings, Guess, GuessResult] = m

      val terminal: GameTerminal[F, Guess, GuessResult] =
        GameTerminal.make(guessParser)
    }
  }

  type MyF[G, A] = StateT[IO, GamePlayState[G], A]

  val numberGuessGameModule = DefaultGameEngine.make(NumberGameSecretGenerator.make[MyF[Int, *]])
  val numberGuessWithFeedbackGameModule = DefaultGameWithFeedbackEngine.make(numberGuessGameModule, NumberGameGuessAnalyzer.make)

//  implicit def optionShow[A](implicit s: Show[A]): Show[Option[A]] = Show.show {
//    case None => ""
//    case Some(a) => s.show(a)
//  }
//
//  implicit def guessResultShow[A]: Show[GuessResult[A]] = Show.show {
//    case GuessResult.AttemptsAvailable => ""
//    case GuessResult.GameFinished(gameResultShow) => gameResultShow.show
//  }
//
//  implicit def guessResultShowWithFB[G, FB](implicit guessResult: Show[domain.GuessResult[G]], fbShow: Show[FB]): Show[GuessResultWithFeedback[domain.GuessResult[G], FB]] = Show.show { result =>
//    val feedback = fbShow.show(result.feedback)
//    if (feedback == "") result.guessResult.show
//    else feedback
//  }

  import GameShowInstances._

  val app = ConsoleGuessGameApp.make(NumberGameSettings.make[MyF[Int, *]], numberGuessWithFeedbackGameModule, _.toInt)
}