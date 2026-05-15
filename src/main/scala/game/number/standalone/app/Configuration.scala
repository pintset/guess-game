package game.number.standalone.app

import cats.{Eq, Monad, Show}
import cats.effect._
import cats.data.{IndexedStateT, ReaderT, StateT}
import cats.effect.std.Console
import cats.implicits.toShow
import cats.mtl.{Ask, Stateful, Tell}
import engine.core.syntax.StatefulOps
import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
import engine.core.{GuessGameApp, GuessGameWithContextApp, HasContext, Services, domain}
import engine.core.domain.{GameId, GuessResult}
import engine.feedback.GuessGameWithFeedbackApp
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.{core, feedback}
import engine.service.core.GamePlay.GamePlayState
import engine.service.core.{GameContext, GameContextBuilder, GamePlay, GamePlayBuilder, GameSecretGenerator, GameService, GameSession, GameSettings, GameStatus, GuessParser}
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
  case class AppState[GT](gameSessions: GameSessionState[GamePlayState[GT]])
  object AppState {
    // TODO Lower does not look good in here. Techinically, for concurrent impl, it should be gameid -> Feedback)
    // answer тоже должен в конечном счёте принадлежать стейту
    def empty[GT] = AppState(GameSessionState[GamePlayState[GT]](Map.empty))
  }

  // Пришлось добавить сеттинги в стейт
  // Нужно будет подумать, можно ли это обойти как-то.
  type MyF[GT, A] = StateT[IO, AppState[GT], A]
  type MyComposedF[A] = StateT[IO, AppState[Guess], A]

  // F могут быть разные. Не обязательно одно и то же
  // Хотя нет — в данном случае одно и то же, потому что сервисы у меня
  // зависят от одно и того же F. Т.е. я все сервисы автоматически должен сейчас залифтить до
  // AppOp

  //  object DefaultGuessGameApp {
  //    def make[F[_]: Stateful[*[_], AppState[G]]: Sync: Console, S, G: Eq](
  //        parser: String => G,
  //        settings: GameSettings[F, S],
  //        secretGenerator: GameSecretGenerator[F, G, S]): GuessGameWithContextApp[F] = new GuessGameWithContextApp[F] {
  //
  //      override implicit def F: Monad[F] = implicitly
  //
  //      override type Settings = S
  //      override type Guess = G
  //      override type GuessResult = domain.GuessResult[Guess]
  //      override type Context = GameContext[Guess]
  //
  //      override val gameSettings: GameSettings[F, Settings] = settings
  //
  //      override val gameContextBuilder: GameContextBuilder[F, Settings, Context] =
  //        GameContextBuilder.make[F, Settings, Guess](secretGenerator)
  //
  //      override val gamePlayBuilder: GamePlayBuilder[F, Context, Guess, GuessResult] = {
  //        implicit val gamesState: Stateful[F, GameSessionState[GamePlayState[Guess]]] = Stateful[F, AppState[Guess]].zoom(_.gameSessions) { (appState, gameSessionState) =>
  //          appState.copy(gameSessions = gameSessionState)
  //        }
  //
  //        core.GamePlayBuilder.make[F, Guess]
  //      }
  //
  //      implicit val guessParser: GuessParser[Guess] = parser(_)
  //
  //      override val terminal: core.GameTerminal[F, Guess, GuessResult] =
  //        core.GameTerminal.make[F, Guess, GuessResult]
  //
  //      override implicit val gameStatus: GameStatus[GuessResult] = new GameStatus[GuessResult] {
  //        override def gameIsFinished(guessResult: GuessResult): Boolean =
  //          guessResult.gameIsFinished
  //      }
  //    }
  //  }

  class StandaloneGuessGameApp[F[_]: Stateful[*[_], AppState[G]]: Sync: Console, S, G: Eq](
      parser: String => G,
      settings: GameSettings[F, S],
      secretGenerator: GameSecretGenerator[F, G, S]
    ) extends GuessGameWithContextApp[F] {
    override implicit def F: Monad[F] = implicitly

    override type Settings = S
    override type Guess = G
    override type GuessResult = domain.GuessResult[Guess]
    override type Context = GameContext[Guess]

    override val gameSettings: GameSettings[F, Settings] = settings

    override val gameContextBuilder: GameContextBuilder[F, Settings, Context] =
      GameContextBuilder.make[F, Settings, Guess](secretGenerator)

    override val gamePlayBuilder: GamePlayBuilder[F, Context, Guess, GuessResult] = {
      implicit val gamesState: Stateful[F, GameSessionState[GamePlayState[Guess]]] = Stateful[F, AppState[Guess]].zoom(_.gameSessions) { (appState, gameSessionState) =>
        appState.copy(gameSessions = gameSessionState)
      }

      core.GamePlayBuilder.make[F, Guess]
    }

    implicit val guessParser: GuessParser[Guess] = parser(_)

    override val terminal: core.GameTerminal[F, Guess, GuessResult] =
      core.GameTerminal.make[F, Guess, GuessResult]

    override implicit val gameStatus: GameStatus[GuessResult] = new GameStatus[GuessResult] {
      override def gameIsFinished(guessResult: GuessResult): Boolean =
        guessResult.gameIsFinished
    }
  }

  val numberGuessGameApp: StandaloneGuessGameApp[MyF[Int, *], Settings, Guess] =
    new StandaloneGuessGameApp(_.toInt, NumberGameSettings.make, NumberGameSecretGenerator.make)

  // TODO .withFeedback
  class StandaloneGuessGameWithFeedbackApp[F[_]: Sync: Console, S, G, FB](
      val baseApp: StandaloneGuessGameApp[F, S, G],
      guessAnalyzer: GuessAnalyzer[G, FB]
    )(
      implicit val S: Show[GuessResultWithFeedback[StandaloneGuessGameApp[F, S, G]#GuessResult, FB]]
    ) extends GuessGameWithContextApp[F] {
    override implicit def F: Monad[F] = baseApp.F

    override type Settings = baseApp.Settings
    override type Guess = baseApp.Guess
    override type GuessResult = GuessResultWithFeedback[baseApp.GuessResult, FB]
    override type Context = baseApp.Context

    override def gameSettings: GameSettings[F, Settings] = baseApp.gameSettings

    override def gameContextBuilder: GameContextBuilder[F, Settings, Context] = baseApp.gameContextBuilder

    override def gamePlayBuilder: GamePlayBuilder[F, Context, Guess, GuessResultWithFeedback[baseApp.GuessResult, FB]] = {
      val feedbackProviderBuilder = (answer: Guess) => {
        GuessFeedbackGenerator.make[F, Guess, FB](answer, guessAnalyzer)
      }

      engine.service.feedback.GamePlayBuilder.make[F, Guess, baseApp.GuessResult, FB](baseApp.gamePlayBuilder, feedbackProviderBuilder)
    }

    import baseApp.guessParser

    override def terminal: core.GameTerminal[F, Guess, GuessResult] =
      core.GameTerminal.make[F, Guess, GuessResult]

    override implicit val gameStatus: GameStatus[GuessResult] = new GameStatus[GuessResult] {
      override def gameIsFinished(guessResult: GuessResult): Boolean =
        baseApp.gameStatus.gameIsFinished(guessResult.guessResult)
    }
  }

  import GameShowInstances._
  val numberGuessGameWithFeedbackApp: GuessGameApp[MyF[Int, *]] = new StandaloneGuessGameWithFeedbackApp(numberGuessGameApp, NumberGameGuessAnalyzer.make)
}