package game.number.standalone.app

import cats.{Eq, Monad, Show}
import cats.effect._
import cats.data.{IndexedStateT, ReaderT, StateT}
import cats.effect.std.Console
import cats.implicits.toShow
import cats.mtl.{Ask, Stateful, Tell}
import engine.core.syntax.StatefulOps
import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
import engine.core.{GuessGameApp, Services, domain}
import engine.core.domain.{GameId, GuessResult}
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.{core, feedback}
import engine.service.core.GamePlay.GamePlayState
import engine.service.core.{GameContext, GameContextBuilder, GamePlay, GamePlayBuilder, GameSecretGenerator, GameService, GameSession, GameSettings, GameStatus}
import engine.service.core.GameSession.GameSessionState
import engine.service.feedback.{GamePlayBuilder, GuessAnalyzer, GuessFeedbackGenerator}
import game.number
import game.number.standalone
import game.number.standalone.app
import game.number.standalone.app.config.GameShowInstances
import game.number.standalone.service.{NumberGameGuessAnalyzer, NumberGameSecretGenerator, NumberGameSettings}

object Configuration {
  type Guess = Int
  type Settings = GuessNumberGameSettings
  type GResult = GuessResult[Guess]
  type Feedback = GuessNumberGameFeedback

  // Migrate answer to some internal ReaderT
  case class AppState[GT](gameSettings: Settings, gameSessions: GameSessionState[GamePlayState[GT]])
  object AppState {
    // TODO Lower does not look good in here. Techinically, for concurrent impl, it should be gameid -> Feedback)
    // answer тоже должен в конечном счёте принадлежать стейту
    def empty[GT] = AppState(GuessNumberGameSettings.default, GameSessionState[GamePlayState[GT]](Map.empty))
  }

  // Пришлось добавить сеттинги в стейт
  // Нужно будет подумать, можно ли это обойти как-то.
  type MyF[GT, A] = StateT[IO, AppState[GT], A]
  type MyComposedF[A] = StateT[IO, AppState[Guess], A]

  // F могут быть разные. Не обязательно одно и то же
  // Хотя нет — в данном случае одно и то же, потому что сервисы у меня
  // зависят от одно и того же F. Т.е. я все сервисы автоматически должен сейчас залифтить до
  // AppOp

//  object DefaultNumberGuessGameApp extends engine.core.GuessGameApp[MyComposedF] {
//    override implicit def F: Monad[MyComposedF] = IndexedStateT.catsDataMonadForIndexedStateT[IO, AppState]
//
//    override type Settings = GuessNumberGameSettings
//    override type Guess = Int
//    override type GuessResult = domain.GuessResult[Guess]
//
//    override def gameSettings: GameSettings[MyComposedF, Settings] =
//      NumberGameSettings.make
//
//    override def gameService: GameService[MyComposedF, Settings, Guess, GuessResult] = {
//      val gameContextBuilder = {
//        val secretGenerator: GameSecretGenerator[MyComposedF, Guess, Settings] = NumberGameSecretGenerator.make
//        GameContextBuilder.make[MyComposedF, Settings, Guess](secretGenerator)
//      }
//
//      val gamePlayBuilder = {
//        implicit val gamesState: Stateful[MyComposedF, GameSessionState[GamePlayState[Guess]]] = Stateful[MyComposedF, AppState].zoom(_.gameSessions) { (appState, gameSessionState) =>
//          appState.copy(gameSessions = gameSessionState)
//        }
//
//        core.GamePlayBuilder.make[MyComposedF, Guess]
//      }
//
//      GameService.make(gameContextBuilder, gamePlayBuilder)
//    }
//
//    override def terminal: core.GameTerminal[MyComposedF, Guess, GuessResult] =
//      core.GameTerminal.make[MyComposedF, Guess, GuessResult](_.toInt)
//
//    override implicit val gameStatus: GameStatus[GuessResult] = new GameStatus[GuessResult] {
//      override def gameIsFinished(guessResult: GuessResult): Boolean =
//        guessResult.gameIsFinished
//    }
//  }

  class DefaultGuessGameApp[GS, GT: Eq](val parser: String => GT, settings: GameSettings[MyF[GT, *], GS], secretGenerator: GameSecretGenerator[MyF[GT, *], GT, GS]) extends engine.core.GuessGameApp[MyF[GT, *]] {
    override implicit def F: Monad[MyF[GT, *]] = IndexedStateT.catsDataMonadForIndexedStateT[IO, AppState[GT]]

    override type Settings = GS
    override type Guess = GT
    override type GuessResult = domain.GuessResult[Guess]

    override def gameSettings: GameSettings[MyF[Guess, *], Settings] = settings

    val gameContextBuilder: GameContextBuilder[MyF[GT, *], GS, GameContext[GT]] =
      GameContextBuilder.make[MyF[Guess, *], Settings, Guess](secretGenerator)

    val gamePlayBuilder: GamePlayBuilder[MyF[GT, *], GameContext[GT], GT, GuessResult] = {
      implicit val gamesState: Stateful[MyF[Guess, *], GameSessionState[GamePlayState[Guess]]] = Stateful[MyF[Guess, *], AppState[Guess]].zoom(_.gameSessions) { (appState, gameSessionState) =>
        appState.copy(gameSessions = gameSessionState)
      }

      core.GamePlayBuilder.make[MyF[Guess, *], Guess]
    }

    override val gameService: GameService[MyF[Guess, *], Settings, Guess, GuessResult] =
      GameService.make(gameContextBuilder, gamePlayBuilder)

    override val terminal: core.GameTerminal[MyF[Guess, *], Guess, GuessResult] =
      core.GameTerminal.make[MyF[Guess, *], Guess, GuessResult](parser)

    override implicit val gameStatus: GameStatus[GuessResult] = new GameStatus[GuessResult] {
      override def gameIsFinished(guessResult: GuessResult): Boolean =
        guessResult.gameIsFinished
    }
  }

  // val numberGuessGameApp = new DefaultGuessGameApp[GuessNumberGameSettings, Int](_.toInt, NumberGameSettings.make, NumberGameSecretGenerator.make)
  val numberGuessGameApp: app.GuessGameApp[MyComposedF, Guess] = new app.GuessGameApp[MyComposedF, Int] {
    override type Settings = game.number.standalone.model.domain.GuessNumberGameSettings

    override def parser: String => Guess = _.toInt

    override def secretGenerator: GameSecretGenerator[MyComposedF, Guess, Settings] =
      NumberGameSecretGenerator.make

    override def gameSettings: GameSettings[MyComposedF, Settings] =
      NumberGameSettings.make
  }

  class DefaultGuessGameAppWithFeedback[GS, GT, Feedback](
      val defaultGuessGameApp: DefaultGuessGameApp[GS, GT],
      guessAnalyzer: GuessAnalyzer[GT, Feedback])(implicit val S: Show[GuessResultWithFeedback[domain.GuessResult[GT], Feedback]]) extends engine.core.GuessGameApp[MyF[GT, *]] {
    override implicit def F: Monad[MyF[GT, *]] = defaultGuessGameApp.F

    override type Settings = defaultGuessGameApp.Settings
    override type Guess = defaultGuessGameApp.Guess
    override type GuessResult = GuessResultWithFeedback[defaultGuessGameApp.GuessResult, Feedback]

    override val gameSettings: GameSettings[MyF[Guess, *], Settings] =
      defaultGuessGameApp.gameSettings

    override val gameService: GameService[MyF[Guess, *], Settings, Guess, GuessResult] = {
      val gamePlayBuilder = {
        val feedbackProviderBuilder = (answer: Guess) => {
          GuessFeedbackGenerator.make[MyF[Guess, *], Guess, Feedback](answer, guessAnalyzer)
        }

        engine.service.feedback.GamePlayBuilder.make(defaultGuessGameApp.gamePlayBuilder, feedbackProviderBuilder)
      }

      GameService.make(defaultGuessGameApp.gameContextBuilder, gamePlayBuilder)
    }

    override def terminal: core.GameTerminal[MyF[GT, *], Guess, GuessResult] =
      core.GameTerminal.make[MyF[Guess, *], Guess, GuessResult](defaultGuessGameApp.parser)

    override implicit val gameStatus: GameStatus[GuessResult] = new GameStatus[GuessResult] {
      override def gameIsFinished(guessResult: GuessResult): Boolean =
        defaultGuessGameApp.gameStatus.gameIsFinished(guessResult.guessResult)
    }
  }

  // import GameShowInstances._
  // val numberGuessGameWithFeedbackApp = new DefaultGuessGameAppWithFeedback(numberGuessGameApp, NumberGameGuessAnalyzer.make)

//  object NumberGuessGameAppWithFeedback extends engine.core.GuessGameApp[MyComposedF] {
//    override implicit def F: Monad[MyComposedF] = IndexedStateT.catsDataMonadForIndexedStateT[IO, AppState]
//
//    override type Settings = GuessNumberGameSettings
//    override type Guess = Int
//    override type GuessResult = GuessResultWithFeedback[domain.GuessResult[Guess], Feedback]
//
//    override def gameSettings: GameSettings[MyComposedF, Settings] =
//      NumberGameSettings.make
//
//    override def gameService: GameService[MyComposedF, Settings, Guess, GuessResult] = {
//      val gameContextBuilder = {
//        val secretGenerator: GameSecretGenerator[MyComposedF, Guess, Settings] = NumberGameSecretGenerator.make
//        GameContextBuilder.make[MyComposedF, Settings, Guess](secretGenerator)
//      }
//
//      val gamePlayBuilder = {
//        val coreGamePlayBuilder = {
//          implicit val gamesState: Stateful[MyComposedF, GameSessionState[GamePlayState[Guess]]] = Stateful[MyComposedF, AppState].zoom(_.gameSessions) { (appState, gameSessionState) =>
//            appState.copy(gameSessions = gameSessionState)
//          }
//
//          core.GamePlayBuilder.make[MyComposedF, Guess]
//        }
//
//        val feedbackProviderBuilder = (answer: Guess) => {
//          val guessAnalyzer: GuessAnalyzer[Guess, Feedback] = NumberGameGuessAnalyzer.make
//          GuessFeedbackGenerator.make[MyComposedF, Guess, Feedback](answer, guessAnalyzer)
//        }
//
//        GamePlayBuilder.make(coreGamePlayBuilder, feedbackProviderBuilder)
//      }
//
//      GameService.make(gameContextBuilder, gamePlayBuilder)
//    }
//
//    override def terminal: core.GameTerminal[MyComposedF, Guess, GuessResult] = {
//      import GameShowInstances._
//      core.GameTerminal.make[MyComposedF, Guess, GuessResult](_.toInt)
//    }
//
//    override implicit val gameStatus: GameStatus[GuessResult] = new GameStatus[GuessResultWithFeedback[GResult, Feedback]] {
//      override def gameIsFinished(guessResult: GuessResultWithFeedback[GResult, Feedback]): Boolean =
//        guessResult.guessResult.gameIsFinished
//    }
//  }
}