package game.number.standalone.app

import cats.Show
import cats.effect._
import cats.data.{ReaderT, StateT}
import cats.implicits.toShow
import cats.mtl.{Ask, Stateful, Tell}
import engine.Syntax.StatefulOps
import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
import engine.core.Services
import engine.core.domain.{GameId, GuessResult}
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core
import engine.service.core.GamePlay.GamePlayState
import engine.service.core.{GameContext, GameContextBuilder, GamePlay, GameSecretGenerator, GameService, GameSession, GameSettings, GameStatus}
import engine.service.core.GameSession.GameSessionState
import engine.service.feedback
import engine.service.feedback.{GamePlayBuilder, GuessAnalyzer, GuessFeedbackGenerator}
import game.number.standalone.app
import game.number.standalone.app.config.GameShowInstances
import game.number.standalone.service.{NumberGameGuessAnalyzer, NumberGameSecretGenerator, NumberGameSettings}

//object Configuration {
//  type Environment = GameService[GameServiceOp, GameSettings] with GameSettingsProvider[IO, GameSettings] with GameShowInstances with GameSettingsInstances
//
//  // type MyComposedF[A] = StateT[IO, AppState, A]
//
//  type MyComposedF[A] = StateT[IO, GamesState, A]
//
//  type AppOp[A] = ReaderT[MyComposedF, Environment, A]
//
//  val liveEnv = new LiveGameService with LiveGameSettingsProvider with LiveGameShowInstances with LiveGameSettingsInstances
//
//  def readEnv: AppOp[Environment] = ReaderT.ask
//}

// Env Reader => GamesState StateT

// -------------------------------

object Configuration {
  type Guess = Int
  type Settings = GuessNumberGameSettings
  type GResult = GuessResult[Guess]
  type Feedback = GuessNumberGameFeedback
  // type GResultWithFeedback = GuessResultWithFeedback[GResult, Feedback]

  // Migrate answer to some internal ReaderT
  case class AppState(gameSettings: Settings, gameSessions: GameSessionState[GamePlayState[Guess]])
  object AppState {
    // TODO Lower does not look good in here. Techinically, for concurrent impl, it should be gameid -> Feedback)
    // answer тоже должен в конечном счёте принадлежать стейту
    def empty = AppState(GuessNumberGameSettings.default, GameSessionState[GamePlayState[Guess]](Map.empty))
  }

  // Пришлось добавить сеттинги в стейт
  // Нужно будет подумать, можно ли это обойти как-то.
  type MyComposedF[A] = StateT[IO, AppState, A]

  // F могут быть разные. Не обязательно одно и то же
  // Хотя нет — в данном случае одно и то же, потому что сервисы у меня
  // зависят от одно и того же F. Т.е. я все сервисы автоматически должен сейчас залифтить до
  // AppOp

  val liveEnv: Environment = new Services[MyComposedF, Guess, GuessResultWithFeedback[GResult, Feedback]] {
    override type Settings = GuessNumberGameSettings

    override val gameSettings: GameSettings[MyComposedF, Settings] = NumberGameSettings.make

    override val gameService = {
      val gameContextBuilder = {
        val secretGenerator: GameSecretGenerator[MyComposedF, Guess, Settings] = NumberGameSecretGenerator.make
        GameContextBuilder.make[MyComposedF, Settings, Guess](secretGenerator)
      }

      val gamePlayBuilder = {
        val coreGamePlayBuilder = {
          implicit val gamesState: Stateful[MyComposedF, GameSessionState[GamePlayState[Guess]]] = Stateful[MyComposedF, AppState].zoom(_.gameSessions) { (appState, gameSessionState) =>
            appState.copy(gameSessions = gameSessionState)
          }

          core.GamePlayBuilder.make[MyComposedF, Guess]
        }

        val feedbackProviderBuilder = (answer: Guess) => {
          val guessAnalyzer: GuessAnalyzer[Guess, Feedback] = NumberGameGuessAnalyzer.make
          GuessFeedbackGenerator.make[MyComposedF, Guess, Feedback](answer, guessAnalyzer)
        }

        GamePlayBuilder.make(coreGamePlayBuilder, feedbackProviderBuilder)
      }


      new GameService[MyComposedF, Settings, GameContext[Guess], Guess, GuessResultWithFeedback[GResult, Feedback]](gameContextBuilder, gamePlayBuilder)
    }

    override val terminal: core.GameTerminal[MyComposedF, Guess, GuessResultWithFeedback[GResult, Feedback]] = {
      import GameShowInstances._

      implicit val guessResultShow: Show[GuessResultWithFeedback[GResult, Feedback]] = Show.show { guessResultWithFeedback =>
        if (guessResultWithFeedback.guessResult.gameIsFinished)
          guessResultWithFeedback.guessResult.show
        else
          guessResultWithFeedback.feedback.show
      }

      core.GameTerminal.make[MyComposedF, Guess, GuessResultWithFeedback[GResult, Feedback]](_.toInt)
    }
  }

  implicit val environmentAsk: Ask[MyComposedF, Environment] = Ask.const[MyComposedF, Environment](liveEnv)

  implicit val gameStatus: GameStatus[GuessResultWithFeedback[GResult, Feedback]] = new GameStatus[GuessResultWithFeedback[GResult, Feedback]] {
    override def gameIsFinished(guessResult: GuessResultWithFeedback[GResult, Feedback]): Boolean =
      guessResult.guessResult.gameIsFinished
  }

  type Environment = Services[MyComposedF, Guess, GuessResultWithFeedback[GResult, Feedback]]

  // type Environment = GameService[GameServiceOp, GameSettings] with GameSettingsProvider[IO, GameSettings] with GameShowInstances with GameSettingsInstances

  // type MyComposedF[A] = StateT[IO, AppState, A]

  type AppOp[A] = ReaderT[MyComposedF, Environment, A]

  // val liveEnv = new LiveGameService with LiveGameSettingsProvider with LiveGameShowInstances with LiveGameSettingsInstances

  def readEnv: AppOp[Environment] = ReaderT.ask
}