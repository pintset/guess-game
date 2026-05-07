package game.number.standalone.app

import cats.{Monad, Show}
import cats.effect._
import cats.data.{IndexedStateT, ReaderT, StateT}
import cats.implicits.toShow
import cats.mtl.{Ask, Stateful, Tell}
import engine.core.syntax.StatefulOps
import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
import engine.core.{GuessGameApp, Services, domain}
import engine.core.domain.{GameId, GuessResult}
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.{core, feedback}
import engine.service.core.GamePlay.GamePlayState
import engine.service.core.{GameContext, GameContextBuilder, GamePlay, GameSecretGenerator, GameService, GameSession, GameSettings, GameStatus}
import engine.service.core.GameSession.GameSessionState
import engine.service.feedback.{GamePlayBuilder, GuessAnalyzer, GuessFeedbackGenerator}
import game.number.standalone.app
import game.number.standalone.app.config.GameShowInstances
import game.number.standalone.service.{NumberGameGuessAnalyzer, NumberGameSecretGenerator, NumberGameSettings}

object Configuration {
  type Guess = Int
  type Settings = GuessNumberGameSettings
  type GResult = GuessResult[Guess]
  type Feedback = GuessNumberGameFeedback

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


  val numberGuessGameApp = new engine.core.GuessGameApp[MyComposedF] {
    override implicit def F: Monad[MyComposedF] = IndexedStateT.catsDataMonadForIndexedStateT[IO, AppState]

    override type Settings = GuessNumberGameSettings
    override type Context = GameContext[Guess]
    override type Guess = Int
    override type GuessResult = GuessResultWithFeedback[domain.GuessResult[Guess], Feedback]

    override def gameSettings: GameSettings[MyComposedF, Settings] =
      NumberGameSettings.make

    override def gameService: GameService[MyComposedF, Settings, Context, Guess, GuessResult] = {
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

      new GameService[MyComposedF, Settings, GameContext[Guess], Guess, GuessResult](gameContextBuilder, gamePlayBuilder)
    }

    override def terminal: core.GameTerminal[MyComposedF, Guess, GuessResult] = {
      import GameShowInstances._
      core.GameTerminal.make[MyComposedF, Guess, GuessResult](_.toInt)
    }

    override implicit val gameStatus: GameStatus[GuessResult] = new GameStatus[GuessResultWithFeedback[GResult, Feedback]] {
      override def gameIsFinished(guessResult: GuessResultWithFeedback[GResult, Feedback]): Boolean =
        guessResult.guessResult.gameIsFinished
    }
  }
}