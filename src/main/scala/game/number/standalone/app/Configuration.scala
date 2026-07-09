package game.number.standalone.app

import cats.{Eq, FlatMap, Monad, Show}
import cats.effect._
import cats.data.StateT
import cats.effect.std.Console
import cats.implicits.toShow
import cats.mtl.{Ask, Stateful}
import engine.core.domain.GuessResult
import engine.core.syntax.StatefulOps
import engine.core.{GuessGameApp, domain}
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core
import engine.service.core.GamePlay.GamePlayState
import engine.service.core.{GameContext, GameContextBuilder, GamePlay, GamePlayBuilder, GameSecretGenerator, GameService, GameServiceWithContext, GameSettings, GameStatus, GameTerminal, GuessParser}
import engine.service.core.GameSession.GameSessionState
import engine.service.feedback.GuessAnalyzer
import game.number.standalone.app.config.GameShowInstances
import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
import game.number.standalone.service.{NumberGameGuessAnalyzer, NumberGameSecretGenerator, NumberGameSettings}

object Configuration {
  type HasGamePlayState[F[_], G, A] = StateT[F, GamePlayState[G], A]

  object HasGamePlayState {
    def apply[F[_]: StateT[*[_], GamePlayState[G], A], G, A]: HasGamePlayState[F, G, A] = implicitly
  }

  object DefaultGameService {
    def make[F[_]: Stateful[*[_], GamePlayState[G]]: Sync, S, G: Eq](gameSettings: GameSettings[F, S], secretGenerator: GameSecretGenerator[F, S, G]): GameServiceWithContext[F, S, G, GuessResult[G], GameContext[G]] = new GameServiceWithContext[F, S, G, GuessResult[G], GameContext[G]] {
      val gameContextBuilder: GameContextBuilder[F, S, GameContext[G]] =
        GameContextBuilder.make(gameSettings, secretGenerator)

      val gamePlayBuilder: GamePlayBuilder[F, G, GuessResult[G], GameContext[G]] =
        core.GamePlayBuilder.make
    }
  }

  object DefaultGameWithFeedbackService {
    def make[F[_]: Stateful[*[_], GamePlayState[G]]: Monad, S, G, R, FB](gameService: GameServiceWithContext[F, S, G, R, GameContext[G]], guessAnalyzer: GuessAnalyzer[G, FB]): GameServiceWithContext[F, S, G, GuessResultWithFeedback[R, FB], GameContext[G]] = new GameServiceWithContext[F, S, G, GuessResultWithFeedback[R, FB], GameContext[G]] {
      val gameContextBuilder: GameContextBuilder[F, S, GameContext[G]] =
        gameService.gameContextBuilder

      val gamePlayBuilder: GamePlayBuilder[F, G, GuessResultWithFeedback[R, FB], GameContext[G]] = {
        implicit val gamePlayState: Ask[F, GamePlayState[G]] = Stateful[F, GamePlayState[G]].toAsk
        engine.service.feedback.GamePlayBuilder.make[F, G, R, FB](gameService.gamePlayBuilder, guessAnalyzer)
      }
    }
  }

  object ConsoleHost {
    def make[F[_]: Console: FlatMap, G, R: Show](
      service: GameService[F, G, R],
      guessParser: GuessParser[G]
    ) = new GuessGameApp[F] {
      type Guess = G
      type GuessResult = R

      val gameService: GameService[F, Guess, GuessResult] = service

      val terminal: GameTerminal[F, Guess, GuessResult] =
        GameTerminal.make(guessParser)
    }
  }

  type MyF[G, A] = StateT[IO, GamePlayState[G], A]

  // Оказывается, можно указывать не все generic параметры! :) ??? Наверное нет, всётаки нужно. Там всё остальное указано
  val numberGameService = DefaultGameService.make(NumberGameSettings.make[MyF[Int, *]], NumberGameSecretGenerator.make[MyF[Int, *]])
  val numberGameWithFeedbackService = DefaultGameWithFeedbackService.make(numberGameService, NumberGameGuessAnalyzer.make)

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

  val app = ConsoleHost.make(numberGameWithFeedbackService, _.toInt)
}