//package game.number.standalone.app
//
//import cats.{Eq, Monad, Show}
//import cats.effect._
//import cats.data.StateT
//import cats.effect.std.Console
//import cats.implicits.toShow
//import cats.mtl.Stateful
//import engine.core.GuessGameApp.Aux
//import engine.core.syntax.StatefulOps
//import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
//import engine.core.{GuessGameApp, GuessGameWithContextApp, domain}
//import engine.feedback.domain.GuessResultWithFeedback
//import engine.service.core
//import engine.service.core.GamePlay.GamePlayState
//import engine.service.core.{GameContext, GameContextBuilder, GamePlayBuilder, GameSecretGenerator, GameSettings, GameStatus, GuessParser}
//import engine.service.core.GameSession.GameSessionState
//import engine.service.feedback.{GuessAnalyzer, GuessFeedbackGenerator}
//import game.number.standalone.app.config.GameShowInstances
//import game.number.standalone.service.{NumberGameGuessAnalyzer, NumberGameSecretGenerator, NumberGameSettings}
//
//object Configuration {
//  // Migrate answer to some internal ReaderT
//  case class AppState[G](gameSessions: GameSessionState[GamePlayState[G]])
//  object AppState {
//    // TODO Lower does not look good in here. Techinically, for concurrent impl, it should be gameid -> Feedback)
//    // answer тоже должен в конечном счёте принадлежать стейту
//    def empty[G] = AppState(GameSessionState[GamePlayState[G]](Map.empty))
//  }
//
//  // F могут быть разные. Не обязательно одно и то же
//  // Хотя нет — в данном случае одно и то же, потому что сервисы у меня
//  // зависят от одно и того же F. Т.е. я все сервисы автоматически должен сейчас залифтить до
//  // AppOp
//
//  //  object DefaultGuessGameApp {
//  //    def make[F[_]: Stateful[*[_], AppState[G]]: Sync: Console, S, G: Eq](
//  //        parser: String => G,
//  //        settings: GameSettings[F, S],
//  //        secretGenerator: GameSecretGenerator[F, G, S]): GuessGameWithContextApp[F] = new GuessGameWithContextApp[F] {
//  //
//  //      override implicit def F: Monad[F] = implicitly
//  //
//  //      override type Settings = S
//  //      override type Guess = G
//  //      override type GuessResult = domain.GuessResult[Guess]
//  //      override type Context = GameContext[Guess]
//  //
//  //      override val gameSettings: GameSettings[F, Settings] = settings
//  //
//  //      override val gameContextBuilder: GameContextBuilder[F, Settings, Context] =
//  //        GameContextBuilder.make[F, Settings, Guess](secretGenerator)
//  //
//  //      override val gamePlayBuilder: GamePlayBuilder[F, Context, Guess, GuessResult] = {
//  //        implicit val gamesState: Stateful[F, GameSessionState[GamePlayState[Guess]]] = Stateful[F, AppState[Guess]].zoom(_.gameSessions) { (appState, gameSessionState) =>
//  //          appState.copy(gameSessions = gameSessionState)
//  //        }
//  //
//  //        core.GamePlayBuilder.make[F, Guess]
//  //      }
//  //
//  //      implicit val guessParser: GuessParser[Guess] = parser(_)
//  //
//  //      override val terminal: core.GameTerminal[F, Guess, GuessResult] =
//  //        core.GameTerminal.make[F, Guess, GuessResult]
//  //
//  //      override implicit val gameStatus: GameStatus[GuessResult] = new GameStatus[GuessResult] {
//  //        override def gameIsFinished(guessResult: GuessResult): Boolean =
//  //          guessResult.gameIsFinished
//  //      }
//  //    }
//  //  }
//
//  // You can use G here, use it in GenericGuessGameApp definition (type refinement for Guess)
//  // or use a couple of instanceOf's
//  // Technically all the types depends on Guess (G). Including F due to stateful
//  // So all the types may be packed up even further
////  trait GenericGuessGameApp[F[_]] extends GuessGameWithContextApp[F] {
////    type GuessResult = domain.GuessResult[Guess]
////    type Context     = GameContext[Guess]
////  }
//
//  type GenericGuessGameApp[F[_], S, G] = GuessGameWithContextApp.Aux[F, S, G, domain.GuessResult[G], GameContext[G]]
//
//  object GenericGuessGameApp {
//    def make[F[_] : Stateful[*[_], AppState[G]] : Sync : Console, S, G: Eq](
//      parser: String => G,
//      settings: GameSettings[F, S],
//      secretGenerator: GameSecretGenerator[F, G, S]
//    ): GenericGuessGameApp[F, S, G] = new GuessGameWithContextApp[F] {
//
//      type Settings = S
//      type Guess = G
//      type GuessResult = domain.GuessResult[Guess]
//      type Context = GameContext[Guess]
//
//      implicit def F: Monad[F] = implicitly
//
//      val gameSettings: GameSettings[F, Settings] = settings
//
//      val gameContextBuilder: GameContextBuilder[F, Settings, Context] =
//        GameContextBuilder.make(secretGenerator)
//
//      val gamePlayBuilder: GamePlayBuilder[F, Context, Guess, GuessResult] = {
//        implicit val gamesState: Stateful[F, GameSessionState[GamePlayState[Guess]]] = Stateful[F, AppState[Guess]].zoom(_.gameSessions) { (appState, gameSessionState) =>
//          appState.copy(gameSessions = gameSessionState)
//        }
//
//        core.GamePlayBuilder.make
//      }
//
//      implicit val guessParser: GuessParser[G] = parser(_)
//
//      val terminal: core.GameTerminal[F, Guess, GuessResult] =
//        core.GameTerminal.make
//
//      implicit val gameStatus: GameStatus[GuessResult] = new GameStatus[GuessResult] {
//        override def gameIsFinished(guessResult: GuessResult): Boolean =
//          guessResult.gameIsFinished
//      }
//    }
//  }
//
////  trait NumberGameGuessProtocol extends GenericGuessGameProtocol {
////    type Settings = GuessNumberGameSettings
////    type Guess = Int
////  }
//
////  val numberGuessGameApp =
////    GenericGuessGameApp.make(_.toInt, NumberGameSettings.make[MyF[Int, *]], NumberGameSecretGenerator.make[MyF[Int, *]])
//
//  val numberGuessGameApp: GenericGuessGameApp[MyF[Int, *], GuessNumberGameSettings, Int] =
//    GenericGuessGameApp.make(_.toInt, NumberGameSettings.make, NumberGameSecretGenerator.make)
//
////  trait GameProtocolWithFeedback extends GameProtocol with ContextGameProtocol {
////    //type BaseProtocol <: GameProtocolWithContext { type Context = GameContext[BaseProtocol#Guess]}
////    type BaseProtocol <: GenericGuessGameProtocol
////    type Feedback
////
////    type Settings = BaseProtocol#Settings
////    type Guess = BaseProtocol#Guess
////    type GuessResult = GuessResultWithFeedback[BaseProtocol#GuessResult, Feedback]
////    type Context = BaseProtocol#Context
////  }
//
//  //type DefaultGuessGameWithFeedbackProtocol = SomeSpecificProtocol with FeedbackGameProtocol
//
////  abstract class GenericGuessGameWithFeedbackApp[F[_], P <: GameProtocolWithFeedback]
////    extends GuessGameWithContextApp[F, P]
////
////  object GenericGuessGameWithFeedbackApp {
////    def make[F[_]: Sync: Console, P <: GameProtocolWithFeedback {
////      type Settings = P#BaseProtocol#Settings;
////      type Context  = P#BaseProtocol#Context;
////      type Guess    = P#BaseProtocol#Guess
////    }](
////        baseApp: GenericGuessGameApp[F, P#BaseProtocol],
////        guessAnalyzer: GuessAnalyzer[P#Guess, P#Feedback]
////      )(implicit S: Show[P#GuessResult]): GenericGuessGameWithFeedbackApp[F, P] = new Gene
////      val F: Monad[F] = baseApp.F
////
////      val gameSettings: GameSettings[F, P#Settings] = baseApp.gameSettings
////
////      val gameContextBuilder: GameContextBuilder[F, P#BaseProtocol#Settings, P#Context] = baseApp.gameContextBuilder
////
////      val gamePlayBuilder: GamePlayBuilder[F, C, G, P#GuessResult, P#Feedback]] = {
////        val feedbackProviderBuilder = (answer: G) => {
////          GuessFeedbackGenerator.make[F, G, P#Feedback](answer, guessAnalyzer)
////        }
////
////        engine.service.feedback.GamePlayBuilder.make[F, P#Guess, P#BaseProtocol#GuessResult, P#Feedback](baseApp.gamePlayBuilder, feedbackProviderBuilder)
////      }
////
////      override def terminal: core.GameTerminal[F, G, GuessResultWithFeedback[domain.GuessResult[P#BaseProtocol#Guess], P#Feedback]] = ???
////
////      override implicit val gameStatus: GameStatus[GuessResultWithFeedback[domain.GuessResult[P#BaseProtocol#Guess], P#Feedback]] = ???
////    }
////  }
//
//  type GenericGuessGameAppWithFeedback[F[_], S, G, R, FB] = GuessGameWithContextApp.Aux[F, S, G, GuessResultWithFeedback[R, FB], GameContext[G]]
//
//  object GenericGuessGameWithFeedbackApp {
//    // TODO .withFeedback
//    def make[F[_]: Sync: Console, S, G, R, FB](baseApp: GuessGameWithContextApp.Aux[F, S, G, R, GameContext[G]], guessAnalyzer: GuessAnalyzer[G, FB]
//    )(implicit S: Show[GuessResultWithFeedback[R, FB]]): GenericGuessGameAppWithFeedback[F, S, G, R, FB] = new GuessGameWithContextApp[F] {
//      type Settings    = S
//      type Guess       = G
//      type Context     = GameContext[G]
//      type GuessResult = GuessResultWithFeedback[R, FB]
//
//      implicit val F: Monad[F] = implicitly
//
//      val gameSettings: GameSettings[F, Settings] = baseApp.gameSettings
//
//      val gameContextBuilder: GameContextBuilder[F, Settings, Context] = baseApp.gameContextBuilder
//
//      val gamePlayBuilder: GamePlayBuilder[F, Context, Guess, GuessResult] = {
//        val feedbackProviderBuilder = (answer: Guess) => {
//          GuessFeedbackGenerator.make(answer, guessAnalyzer)
//        }
//
//        engine.service.feedback.GamePlayBuilder.make[F, Guess, baseApp.GuessResult, FB](baseApp.gamePlayBuilder, feedbackProviderBuilder)
//      }
//
//      val terminal: core.GameTerminal[F, Guess, GuessResult] = new core.GameTerminal[F, Guess, GuessResult] {
//        override def getNextGuess: F[Guess] = baseApp.terminal.getNextGuess
//        override def showGuessResult(guessResult: GuessResult): F[Unit] =
//          Console[F].println(guessResult.show)
//      }
//
//      implicit val gameStatus: GameStatus[GuessResult] = new GameStatus[GuessResult] {
//        override def gameIsFinished(guessResult: GuessResult): Boolean =
//          baseApp.gameStatus.gameIsFinished(guessResult.guessResult)
//      }
//    }
//  }
//
//  // type Feedback = GuessNumberGameFeedback
//
//  // Пришлось добавить сеттинги в стейт
//  // Нужно будет подумать, можно ли это обойти как-то.
//  type MyF[G, A] = StateT[IO, AppState[G], A]
//  // type MyComposedF[A] = StateT[IO, AppState[NumberGameGuessProtocol], A]
//
////  trait NumberGameGuessWithFeedbackProtocol extends GameProtocolWithFeedback {
////    type BaseProtocol = NumberGameGuessProtocol
////    type Feedback = GuessNumberGameFeedback
////  }
////
//
//  import GameShowInstances._
//
//  val numberGuessGameWithFeedbackApp =
//    GenericGuessGameWithFeedbackApp.make(numberGuessGameApp, NumberGameGuessAnalyzer.make)
////  val numberGuessGameWithFeedbackApp =
////    GenericGuessGameWithFeedbackApp.make(numberGuessGameApp)(NumberGameGuessAnalyzer.make)
//}