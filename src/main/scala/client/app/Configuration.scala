package client.app

import cats.effect._
import cats.data.{ReaderT, StateT}
import cats.mtl.{Ask, Stateful, Tell}
import engine.Syntax.StatefulOps
import client.app.config.GameShowInstances
import client.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
import client.service.{NumberGameGuessAnalyzer, NumberGameSecretGenerator, NumberGameSettings}
import engine.core.Services
import engine.core.domain.{GameId, GuessResult}
import engine.service.core
import engine.service.core.GamePlay.GamePlayState
import engine.service.core.{GamePlay, GameSecretGenerator, GameSession, GameSettings}
import engine.service.core.GameSession.GameSessionState
import engine.service.feedback
import engine.service.feedback.{GameTerminal, GuessAnalyzer, GuessFeedbackProvider}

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
  type GResult[X] = GuessResult[X]
  type Feedback = GuessNumberGameFeedback

  // Migrate answer to some internal ReaderT
  case class AppState(gameSettings: Settings, gameSessions: GameSessionState[GamePlayState[Guess]], feedback: Feedback, answer: Guess)
  object AppState {
    // TODO Lower does not look good in here. Techinically, for concurrent impl, it should be gameid -> Feedback)
    // answer тоже должен в конечном счёте принадлежать стейту
    def empty = AppState(GuessNumberGameSettings.default, GameSessionState[GamePlayState[Guess]](Map.empty), GuessNumberGameFeedback.Lower, 0)
  }

  // Пришлось добавить сеттинги в стейт
  // Нужно будет подумать, можно ли это обойти как-то.
  type MyComposedF[A] = StateT[IO, AppState, A]

  // F могут быть разные. Не обязательно одно и то же
  // Хотя нет — в данном случае одно и то же, потому что сервисы у меня
  // зависят от одно и того же F. Т.е. я все сервисы автоматически должен сейчас залифтить до
  // AppOp

  implicit val feedBackStateful: Stateful[MyComposedF, Feedback] = Stateful[MyComposedF, AppState].zoom(_.feedback) { (appState, feedback) =>
    appState.copy(feedback = feedback)
  }

  val answerStateful: Stateful[MyComposedF, Guess] = Stateful[MyComposedF, AppState].zoom(_.answer) { (appState, answer) =>
    appState.copy(answer = answer)
  }

  // Нужен GuessFeedbackProvider.make и GamePlayServiceFactory.makeServer
  implicit val answerAsk: Ask[MyComposedF, Guess] = answerStateful.toAsk

  val guessFeedbackProvider: GuessFeedbackProvider[MyComposedF, Guess] = {
    val guessAnalyzer: GuessAnalyzer[Guess, Feedback] = NumberGameGuessAnalyzer.make
    GuessFeedbackProvider.make[MyComposedF, Guess, Feedback](guessAnalyzer)
  }

  val liveEnv: Environment = new Services[MyComposedF, Guess] {
    override type Settings = GuessNumberGameSettings

    override val gameSettings: GameSettings[MyComposedF, Settings] = NumberGameSettings.make

    override val gameSession: GameSession[MyComposedF, GuessNumberGameSettings, Guess] = {
      val gameSession = {
        implicit val answerTell: Tell[MyComposedF, Guess] = answerStateful.toTell
        implicit val gamesState: Stateful[MyComposedF, GameSessionState[GamePlayState[Guess]]] = Stateful[MyComposedF, AppState].zoom(_.gameSessions) { (appState, gameSessionState) =>
          appState.copy(gameSessions = gameSessionState)
        }
        val secretGenerator: GameSecretGenerator[MyComposedF, Guess, Settings] = NumberGameSecretGenerator.make
        val gamePlayServiceFactory: GameId => GamePlay[MyComposedF, Guess] = gameId => GameSession.gamePlayFactory[MyComposedF, Guess](gameId)
        core.GameSession.make(secretGenerator, gamePlayServiceFactory)
      }

      feedback.GameSession.make(gameSession, guessFeedbackProvider)
    }

    override val terminal: core.GameTerminal[MyComposedF, Guess, GResult] = {
      val gameTerminal = core.GameTerminal.make[MyComposedF, Guess, GResult](_.toInt)

      import GameShowInstances._
      implicit val feedbackAsk: Ask[MyComposedF, Feedback] = feedBackStateful.toAsk
      feedback.GameTerminal.make[MyComposedF, Guess, GResult, Feedback](gameTerminal)
    }
  }

  implicit val environmentAsk: Ask[MyComposedF, Environment] = Ask.const[MyComposedF, Environment](liveEnv)

  type Environment = Services[MyComposedF, Guess]

  // type Environment = GameService[GameServiceOp, GameSettings] with GameSettingsProvider[IO, GameSettings] with GameShowInstances with GameSettingsInstances

  // type MyComposedF[A] = StateT[IO, AppState, A]

  type AppOp[A] = ReaderT[MyComposedF, Environment, A]

  // val liveEnv = new LiveGameService with LiveGameSettingsProvider with LiveGameShowInstances with LiveGameSettingsInstances

  def readEnv: AppOp[Environment] = ReaderT.ask
}