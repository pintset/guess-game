package game.number.standalone.app

import cats.{Eq, Monad, Show}
import cats.effect._
import cats.data.{IndexedStateT, ReaderT, StateT}
import cats.effect.std.Console
import cats.implicits.toShow
import cats.mtl.{Ask, Stateful, Tell}
import engine.core.syntax.StatefulOps
import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
import engine.core.{GameProtocol, GuessGameApp, GuessGameWithContextApp, HasContext, Services, domain}
import engine.core.HasContext.GameProtocolWithContext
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
  // Migrate answer to some internal ReaderT
  case class AppState[GT](gameSessions: GameSessionState[GamePlayState[GT]])
  object AppState {
    // TODO Lower does not look good in here. Techinically, for concurrent impl, it should be gameid -> Feedback)
    // answer тоже должен в конечном счёте принадлежать стейту
    def empty[GT] = AppState(GameSessionState[GamePlayState[GT]](Map.empty))
  }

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

  trait GenericGuessGameProtocol extends GameProtocolWithContext {
    type GuessResult = domain.GuessResult[Guess]
    type Context = GameContext[Guess]
  }

  class GenericGuessGameApp[F[_]: Stateful[*[_], AppState[P#Guess]]: Sync: Console, P <: GenericGuessGameProtocol](
      parser: String => P#Guess,
      settings: GameSettings[F, P#Settings],
      secretGenerator: GameSecretGenerator[F, P#Guess, P#Settings]
    )(implicit guessEq: Eq[P#Guess]) extends GuessGameWithContextApp[F, P] {
    override implicit def F: Monad[F] = implicitly

    override val gameSettings: GameSettings[F, P#Settings] = settings

    override val gameContextBuilder: GameContextBuilder[F, P#Settings,P#Context] =
      // TODO Этот make зависит от конкретного контекста GameContext[Guess]
      GameContextBuilder.make[F, P#Settings, P#Guess](secretGenerator)

    override val gamePlayBuilder: GamePlayBuilder[F, P#Context, P#Guess, P#GuessResult] = {
      implicit val gamesState: Stateful[F, GameSessionState[GamePlayState[P#Guess]]] = Stateful[F, AppState[P#Guess]].zoom(_.gameSessions) { (appState, gameSessionState) =>
        appState.copy(gameSessions = gameSessionState)
      }

      core.GamePlayBuilder.make[F, P#Guess]
    }

    implicit val guessParser: GuessParser[P#Guess] = parser(_)

    override val terminal: core.GameTerminal[F, P#Guess, P#GuessResult] =
      core.GameTerminal.make[F, P#Guess, P#GuessResult]

    override implicit val gameStatus: GameStatus[P#GuessResult] = new GameStatus[P#GuessResult] {
      override def gameIsFinished(guessResult: P#GuessResult): Boolean =
        guessResult.gameIsFinished
    }
  }

  trait NumberGameGuessProtocol extends GenericGuessGameProtocol {
    type Settings = GuessNumberGameSettings
    type Guess = Int
  }

  val numberGuessGameApp: GenericGuessGameApp[MyF[NumberGameGuessProtocol#Guess, *], NumberGameGuessProtocol] =
    new GenericGuessGameApp(_.toInt, NumberGameSettings.make, NumberGameSecretGenerator.make)

  trait GameProtocolWithFeedback extends GameProtocolWithContext {
    //type BaseProtocol <: GameProtocolWithContext { type Context = GameContext[BaseProtocol#Guess]}
    type BaseProtocol <: GenericGuessGameProtocol
    type Feedback

    type Settings = BaseProtocol#Settings
    type Guess = BaseProtocol#Guess
    type GuessResult = GuessResultWithFeedback[BaseProtocol#GuessResult, Feedback]
    type Context = BaseProtocol#Context
  }

  //type DefaultGuessGameWithFeedbackProtocol = SomeSpecificProtocol with FeedbackGameProtocol

  // TODO .withFeedback
  class GenericGuessGameWithFeedbackApp[F[_]: Sync: Console, P <: GameProtocolWithFeedback](
      val baseApp: GenericGuessGameApp[F, P#BaseProtocol],
      guessAnalyzer: GuessAnalyzer[P#Guess, P#Feedback]
    )(
      implicit val S: Show[P#GuessResult]
    ) extends GuessGameWithContextApp[F, P] {
    override implicit def F: Monad[F] = baseApp.F

    override def gameSettings: GameSettings[F, P#Settings] = baseApp.gameSettings

    override def gameContextBuilder: GameContextBuilder[F, P#Settings, P#Context] = baseApp.gameContextBuilder

    override def gamePlayBuilder: GamePlayBuilder[F, P#Context, P#Guess, P#GuessResult] = {
      val feedbackProviderBuilder = (answer: P#Guess) => {
        GuessFeedbackGenerator.make[F, P#Guess, P#Feedback](answer, guessAnalyzer)
      }

      engine.service.feedback.GamePlayBuilder.make[F, P#Guess, P#BaseProtocol#GuessResult, P#Feedback](baseApp.gamePlayBuilder, feedbackProviderBuilder)

    }

    import baseApp.guessParser

    override def terminal: core.GameTerminal[F, P#Guess, P#GuessResult] =
      core.GameTerminal.make[F, P#Guess, P#GuessResult]

    override implicit val gameStatus: GameStatus[P#GuessResult] = new GameStatus[P#GuessResult] {
      override def gameIsFinished(guessResult: P#GuessResult): Boolean =
        baseApp.gameStatus.gameIsFinished(guessResult.guessResult)
    }
  }

  // type Feedback = GuessNumberGameFeedback
  type Guess = Int
  type Settings = GuessNumberGameSettings
  type GResult = GuessResult[Guess]
  type Feedback = GuessNumberGameFeedback

  // Пришлось добавить сеттинги в стейт
  // Нужно будет подумать, можно ли это обойти как-то.
  type MyF[GT, A] = StateT[IO, AppState[GT], A]
  type MyComposedF[A] = StateT[IO, AppState[Guess], A]

  trait NumberGameGuessWithFeedbackProtocol extends GameProtocolWithFeedback {
    type BaseProtocol = NumberGameGuessProtocol
    type Feedback = GuessNumberGameFeedback
  }

  import GameShowInstances._
  val numberGuessGameWithFeedbackApp = new GenericGuessGameWithFeedbackApp[MyF[Int, *], NumberGameGuessWithFeedbackProtocol](numberGuessGameApp, NumberGameGuessAnalyzer.make)
  //val numberGuessGameWithFeedbackApp = new GenericGuessGameWithFeedbackApp[MyF[NumberGameGuessWithFeedbackProtocol#Guess, *], NumberGameGuessWithFeedbackProtocol](numberGuessGameApp, NumberGameGuessAnalyzer.make)
}