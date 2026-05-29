package game.number.standalone.app

import cats._
import cats.data.StateT
import cats.implicits._
import cats.effect.std.Console
import cats.effect._
import cats.effect.implicits._
import cats.mtl.Stateful
import engine.core.{GuessGameApp, domain}
import engine.core.syntax._
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core.GamePlay.GamePlayState
import engine.service.core.GameSession.GameSessionState
import engine.service.core.{GameContext, GameContextBuilder, GamePlayBuilder, GameSecretGenerator, GameService, GameSettings, GameStatus, GameTerminal, GuessParser}
import engine.service.feedback.{GuessAnalyzer, GuessFeedbackGenerator}
import game.number.standalone.app.Configuration.{AppState, MyF}
import game.number.standalone.app.config.GameShowInstances
import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
import game.number.standalone.service.{NumberGameGuessAnalyzer, NumberGameSecretGenerator, NumberGameSettings}
import org.http4s.ember.core

object MixConfiguration {
  trait HasMonad extends GuessGameApp[MyF[Int, *]] {
    def F: Monad[MyF[Int, *]]
  }

  trait NumberGameSettings extends GuessGameApp[MyF[Int, *]] {
    type Settings = GuessNumberGameSettings
    val gameSettings: GameSettings[MyF[Int, *], Settings] = NumberGameSettings.make
  }

  trait IntGuess extends GuessGameApp[MyF[Int, *]] {
    type Guess = Int
    implicit val guessParser: GuessParser[Int] = (s: String) => s.toInt
  }

  trait NumberGameSecretGenerator extends GuessGameApp[MyF[Int, *]] {
    self: GuessGameApp[MyF[Int, *]] { type Settings = GuessNumberGameSettings; type Guess = Int } =>

    lazy val secretGenerator: GameSecretGenerator[MyF[Int, *], Guess, Settings] =
      NumberGameSecretGenerator.make[MyF[Int, *]]
  }

  trait BaseGamePlay extends GuessGameApp[MyF[Int, *]] {
    self: NumberGameSecretGenerator with IntGuess with HasMonad =>

    // implicit val F: Monad[MyF[Int, *]] = implicitly
    // implicit lazy val F: Monad[MyF[Int, *]] = implicitly[Monad[MyF[Int, *]]]
    type Context = GameContext[Guess]

    val gameContextBuilder: GameContextBuilder[MyF[Int, *], Settings, Context] =
      GameContextBuilder.make(secretGenerator)

    // Защищённые «сырые» версии, возвращающие простой domain.GuessResult
    protected def baseGamePlayBuilder: GamePlayBuilder[MyF[Int, *], Context, Guess, domain.GuessResult[Guess]] = {
      implicit val gamesState: Stateful[MyF[Int, *], GameSessionState[GamePlayState[Guess]]] =
        Stateful[MyF[Int, *], AppState[Guess]].zoom(_.gameSessions)((app, gs) => app.copy(gameSessions = gs))
      GamePlayBuilder.make
    }

    protected def baseTerminal: GameTerminal[MyF[Int, *], Guess, domain.GuessResult[Guess]] =
      GameTerminal.make

    protected def baseGameStatus: GameStatus[domain.GuessResult[Guess]] =
      (gr: domain.GuessResult[Guess]) => gr.gameIsFinished

    // Абстрактные члены, которые будут конкретизированы в NoFeedback или Feedback
    def gamePlayBuilder: GamePlayBuilder[MyF[Int, *], Context, Guess, GuessResult]
    def terminal: GameTerminal[MyF[Int, *], Guess, GuessResult]

    // implicit def gameStatus: GameStatus[GuessResult]

    lazy val gameService: GameService[MyF[Int, *], Settings, Guess, GuessResult] =
      new GameService[MyF[Int, *], Settings, Guess, GuessResult] {
        def createGame(s: Settings) = gameContextBuilder.buildContext(s) >>= gamePlayBuilder.buildGamePlay
      }
  }

  trait NoFeedback extends GuessGameApp[MyF[Int, *]] {
    self: BaseGamePlay =>

    type GuessResult = domain.GuessResult[Guess]

    val gamePlayBuilder: GamePlayBuilder[MyF[Int, *], Context, Guess, GuessResult] = baseGamePlayBuilder
    val terminal: GameTerminal[MyF[Int, *], Guess, GuessResult] = baseTerminal
    implicit val gameStatus: GameStatus[GuessResult] = baseGameStatus
  }

  trait Feedback extends GuessGameApp[MyF[Int, *]] {
    self: BaseGamePlay with IntGuess =>

    type FB = GuessNumberGameFeedback
    val guessAnalyzer: GuessAnalyzer[Guess, FB] = NumberGameGuessAnalyzer.make

    import GameShowInstances._
    implicit val showFeedback: Show[GuessResultWithFeedback[domain.GuessResult[Guess], FB]] = Show.show { r =>
      r.feedback.show
    }

    type GuessResult = GuessResultWithFeedback[domain.GuessResult[Guess], FB]

    lazy val gamePlayBuilder: GamePlayBuilder[MyF[Int, *], Context, Guess, GuessResult] = {
      val feedbackProviderBuilder = (answer: Guess) => GuessFeedbackGenerator.make[MyF[Int, *], Guess, FB](answer, guessAnalyzer)
      engine.service.feedback.GamePlayBuilder.make[MyF[Int, *], Guess, domain.GuessResult[Guess], FB](baseGamePlayBuilder, feedbackProviderBuilder)
    }

    lazy val terminal: GameTerminal[MyF[Int, *], Guess, GuessResult] =
      new GameTerminal[MyF[Int, *], Guess, GuessResult] {
        def getNextGuess = baseTerminal.getNextGuess
        def showGuessResult(gr: GuessResult) = Console[MyF[Int, *]].println(gr.show)
      }

    implicit lazy val gameStatus: GameStatus[GuessResult] =
      (gr: GuessResult) => baseGameStatus.gameIsFinished(gr.guessResult)
  }

  trait MyMonadInstance extends HasMonad {
    // используем def с реализацией, чтобы избежать рекурсии
    override val F: Monad[MyF[Int, *]] = Monad[StateT[IO, AppState[Int], *]]
  }

//  val gameWithoutFeedback = new GuessGameApp[MyF[Int, *]]
//    with BaseGamePlay
//    with NumberGameSettings
//    with IntGuess
//    with NumberGameSecretGenerator
//    with NoFeedback // With Some GuessResult
//    with MyMonadInstance
//
//  val gameWithFeedback = new GuessGameApp[MyF[Int, *]]
//    with BaseGamePlay
//    with NumberGameSettings
//    with IntGuess
//    with NumberGameSecretGenerator
//    with Feedback
//    with MyMonadInstance

  val gameWithoutFeedback = new GuessGameApp[MyF[Int, *]]
    with NumberGameSettings
    with IntGuess
    with NumberGameSecretGenerator
    with BaseGamePlay
    with NoFeedback
    with MyMonadInstance

  val gameWithFeedback = new GuessGameApp[MyF[Int, *]]
    with BaseGamePlay
    with Feedback
    with NumberGameSettings
    with NumberGameSecretGenerator
    with IntGuess
    with MyMonadInstance
}

//  trait StandardGamePlay extends GuessGameApp[MyF[Int, *]] {
//    self: NumberGameSecretGenerator with IntGuess =>
//
//    implicit val F: Monad[MyF[Int, *]] = implicitly
//
//    type GuessResult = domain.GuessResult[Guess]
//    type Context     = GameContext[Guess]
//
//    val gameContextBuilder: GameContextBuilder[MyF[Int, *], Settings, Context] =
//      GameContextBuilder.make(secretGenerator)
//
//    val gamePlayBuilder: GamePlayBuilder[MyF[Int, *], Context, Guess, GuessResult] = {
//      implicit val gamesState: Stateful[MyF[Int, *], GameSessionState[GamePlayState[Guess]]] =
//        Stateful[MyF[Int, *], AppState[Guess]].zoom(_.gameSessions)((app, gs) => app.copy(gameSessions = gs))
//      GamePlayBuilder.make
//    }
//
//    val gameService: GameService[MyF[Int, *], Settings, Guess, GuessResult] =
//      new GameService[MyF[Int, *], Settings, Guess, GuessResult] {
//        def createGame(s: Settings) = gameContextBuilder.buildContext(s) >>= gamePlayBuilder.buildGamePlay
//      }
//
//    val terminal: GameTerminal[MyF[Int, *], Guess, GuessResult] = GameTerminal.make
//
//    implicit val gameStatus: GameStatus[GuessResult] = (gr: GuessResult) => gr.gameIsFinished
//  }

//  trait Feedback extends GuessGameApp[MyF[Int, *]] {
//    self: StandardGamePlay =>  // получаем доступ к gamePlayBuilder, terminal, gameStatus
//
//    type Guess = Int
//    type FB = GuessNumberGameFeedback  // конкретный тип обратной связи
//    type GuessResult = GuessResultWithFeedback[domain.GuessResult[Guess], FB]
//
//    val guessAnalyzer: GuessAnalyzer[Guess, FB] = NumberGameGuessAnalyzer.make
//
//    abstract override def gamePlayBuilder: GamePlayBuilder[MyF[Int, *], Context, Guess, GuessResult] = {
//      val feedbackProviderBuilder = (answer: Guess) => GuessFeedbackGenerator.make[MyF[Int, *], Guess, FB](answer, guessAnalyzer)
//
//      engine.service.feedback.GamePlayBuilder.make[MyF[Int, *], Guess, domain.GuessResult[Guess], FB](self.gamePlayBuilder, feedbackProviderBuilder)
//    }
//
//    implicit val showFeedback: Show[GuessResult] = ???
//
//    override val terminal: GameTerminal[MyF[Int, *], Guess, GuessResult] =
//      new GameTerminal[MyF[Int, *], Guess, GuessResult] {
//        def getNextGuess = self.terminal.getNextGuess
//        def showGuessResult(gr: GuessResult) = Console[MyF[Int, *]].println(gr.show)
//      }
//
//    override implicit val gameStatus: GameStatus[GuessResult] =
//      (gr: GuessResult) => gr.guessResult.gameIsFinished
//  }
