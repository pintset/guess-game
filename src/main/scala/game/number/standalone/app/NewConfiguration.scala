//package game.number.standalone.app
//
//import cats.{Eq, Monad, Show}
//import cats.effect._
//import cats.data.StateT
//import cats.effect.std.Console
//import cats.mtl.Stateful
//import engine.core.HasContext.GameProtocolWithContext
//import engine.core.syntax.StatefulOps
//import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
//import engine.core.{GuessGameWithContextApp, domain}
//import engine.feedback.domain.GuessResultWithFeedback
//import engine.service.core
//import engine.service.core.GamePlay.GamePlayState
//import engine.service.core.{GameContext, GameContextBuilder, GamePlay, GamePlayBuilder, GameSecretGenerator, GameService, GameSession, GameSettings, GameStatus, GuessParser, NewGameContext}
//import engine.service.core.GameSession.GameSessionState
//import engine.service.feedback.{GamePlayBuilder, GuessAnalyzer, GuessFeedbackGenerator}
//import game.number
//import game.number.standalone
//import game.number.standalone.app
//import game.number.standalone.app.Configuration.{GameProtocolWithFeedback, NumberGameGuessProtocol}
//import game.number.standalone.app.config.GameShowInstances
//import game.number.standalone.service.{NumberGameGuessAnalyzer, NumberGameSecretGenerator, NumberGameSettings}
//
//object NewConfiguration {
//  // Migrate answer to some internal ReaderT
//  case class AppState[G](gamePlayState: GamePlayState[G])
//  object AppState {
//    def empty[G]: AppState[G] = AppState(GamePlayState.initial[G])
//  }
//
//  trait GenericGuessGameProtocol extends GameProtocolWithContext {
//    type GuessResult = domain.GuessResult[Guess]
//    type Context = NewGameContext[Guess]
//  }
//
//  class GenericGuessGameApp[F[_]: Stateful[*[_], AppState[P#Guess]]: Sync: Console, P <: GenericGuessGameProtocol](
//      parser: String => P#Guess,
//      settings: GameSettings[F, P#Settings],
//      secretGenerator: GameSecretGenerator[F, P#Guess, P#Settings]
//    )(implicit guessEq: Eq[P#Guess]) extends GuessGameWithContextApp[F, P] {
//    override implicit def F: Monad[F] = implicitly
//
//    override val gameSettings: GameSettings[F, P#Settings] = settings
//
//    override val gameContextBuilder: GameContextBuilder[F, P#Settings,P#Context] =
//      GameContextBuilder.newMake[F, P#Settings, P#Guess](secretGenerator)
//
//    override val gamePlayBuilder: GamePlayBuilder[F, P#Context, P#Guess, P#GuessResult] = {
//      implicit val gamesState: Stateful[F, GamePlayState[P#Guess]] = Stateful[F, AppState[P#Guess]].zoom(_.gamePlayState) { (appState, newGamePlayState) =>
//        appState.copy(gamePlayState = newGamePlayState)
//      }
//
//      core.GamePlayBuilder.newMake[F, P#Guess]
//    }
//
//    implicit val guessParser: GuessParser[P#Guess] = parser(_)
//
//    override val terminal: core.GameTerminal[F, P#Guess, P#GuessResult] =
//      core.GameTerminal.make[F, P#Guess, P#GuessResult]
//
//    override implicit val gameStatus: GameStatus[P#GuessResult] = new GameStatus[P#GuessResult] {
//      override def gameIsFinished(guessResult: P#GuessResult): Boolean =
//        guessResult.gameIsFinished
//    }
//  }
//
//  trait NumberGameGuessProtocol extends GenericGuessGameProtocol {
//    type Settings = GuessNumberGameSettings
//    type Guess = Int
//  }
//
//  type MyF[G, A] = StateT[IO, AppState[G], A]
//
//  val numberGuessGameApp: GenericGuessGameApp[MyF[NumberGameGuessProtocol#Guess, *], NumberGameGuessProtocol] =
//    new GenericGuessGameApp(_.toInt, NumberGameSettings.make, NumberGameSecretGenerator.make)
//
//  trait GameProtocolWithFeedback extends GameProtocolWithContext {
//    //type BaseProtocol <: GameProtocolWithContext { type Context = GameContext[BaseProtocol#Guess]}
//    type BaseProtocol <: GenericGuessGameProtocol
//    type Feedback
//
//    type Settings = BaseProtocol#Settings
//    type Guess = BaseProtocol#Guess
//    type GuessResult = GuessResultWithFeedback[BaseProtocol#GuessResult, Feedback]
//    type Context = BaseProtocol#Context
//  }
//
//  // TODO .withFeedback
//  class GenericGuessGameWithFeedbackApp[F[_]: Sync: Console, P <: GameProtocolWithFeedback](
//      val baseApp: GenericGuessGameApp[F, P#BaseProtocol],
//      guessAnalyzer: GuessAnalyzer[P#Guess, P#Feedback]
//    )(
//      implicit val S: Show[P#GuessResult]
//    ) extends GuessGameWithContextApp[F, P] {
//    override implicit def F: Monad[F] = baseApp.F
//
//    override def gameSettings: GameSettings[F, P#Settings] = baseApp.gameSettings
//
//    override def gameContextBuilder: GameContextBuilder[F, P#Settings, P#Context] = baseApp.gameContextBuilder
//
//    override def gamePlayBuilder: GamePlayBuilder[F, P#Context, P#Guess, P#GuessResult] = {
//      val feedbackProviderBuilder = (answer: P#Guess) => {
//        GuessFeedbackGenerator.make[F, P#Guess, P#Feedback](answer, guessAnalyzer)
//      }
//
//      engine.service.feedback.GamePlayBuilder.newMake[F, P#Guess, P#BaseProtocol#GuessResult, P#Feedback](baseApp.gamePlayBuilder, feedbackProviderBuilder)
//
//    }
//
//    import baseApp.guessParser
//
//    override def terminal: core.GameTerminal[F, P#Guess, P#GuessResult] =
//      core.GameTerminal.make[F, P#Guess, P#GuessResult]
//
//    override implicit val gameStatus: GameStatus[P#GuessResult] = new GameStatus[P#GuessResult] {
//      override def gameIsFinished(guessResult: P#GuessResult): Boolean =
//        baseApp.gameStatus.gameIsFinished(guessResult.guessResult)
//    }
//  }
//
//  trait NumberGameGuessWithFeedbackProtocol extends GameProtocolWithFeedback {
//    type BaseProtocol = NumberGameGuessProtocol
//    type Feedback = GuessNumberGameFeedback
//  }
//
//  import GameShowInstances._
//  val numberGuessGameWithFeedbackApp = new GenericGuessGameWithFeedbackApp[MyF[Int, *], NumberGameGuessWithFeedbackProtocol](numberGuessGameApp, NumberGameGuessAnalyzer.make)
//}
