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
import game.number.standalone.app.config.GameShowInstances
import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
import game.number.standalone.service.{NumberGameGuessAnalyzer, NumberGameSecretGenerator, NumberGameSettings}
import org.http4s.ember.core

object MixConfiguration {
  case class AppState[G](gameSessions: GameSessionState[GamePlayState[G]])
  object AppState {
    // TODO Lower does not look good in here. Techinically, for concurrent impl, it should be gameid -> Feedback)
    // answer тоже должен в конечном счёте принадлежать стейту
    def empty[G] = AppState(GameSessionState[GamePlayState[G]](Map.empty))
  }

  trait HasMonad extends GuessGameApp {
    implicit def F: Monad[F]
  }

  trait NumberGameSettings extends GuessGameApp {
    type Settings = GuessNumberGameSettings

    implicit def syncF: Sync[F]
    implicit def consoleF: Console[F]

    val gameSettings: GameSettings[F, Settings] = NumberGameSettings.make
  }

  trait IntGuess extends GuessGameApp {
    type Guess = Int
    implicit val guessParser: GuessParser[Int] = (s: String) => s.toInt
  }

  trait NumberGameSecretGenerator extends GuessGameApp {
    self: GuessGameApp { type Settings = GuessNumberGameSettings; type Guess = Int } =>

    implicit def syncF: Sync[F]

    lazy val secretGenerator: GameSecretGenerator[F, Guess, Settings] =
      NumberGameSecretGenerator.make[F]
  }

  trait BaseGamePlay extends GuessGameApp {
    self: NumberGameSecretGenerator with IntGuess with HasMonad =>

    implicit def statefulF: Stateful[F, AppState[Guess]]
    implicit def consoleF: Console[F]

    // implicit val F: Monad[MyF[Int, *]] = implicitly
    // implicit lazy val F: Monad[MyF[Int, *]] = implicitly[Monad[MyF[Int, *]]]
    type Context = GameContext[Guess]

    val gameContextBuilder: GameContextBuilder[F, Settings, Context] =
      GameContextBuilder.make(secretGenerator)

    // Защищённые «сырые» версии, возвращающие простой domain.GuessResult
    protected def baseGamePlayBuilder: GamePlayBuilder[F, Context, Guess, domain.GuessResult[Guess]] = {
      implicit val gamesState: Stateful[F, GameSessionState[GamePlayState[Guess]]] =
        Stateful[F, AppState[Guess]].zoom(_.gameSessions)((app, gs) => app.copy(gameSessions = gs))
      GamePlayBuilder.make
    }

    protected def baseTerminal: GameTerminal[F, Guess, domain.GuessResult[Guess]] =
      GameTerminal.make

    protected def baseGameStatus: GameStatus[domain.GuessResult[Guess]] =
      (gr: domain.GuessResult[Guess]) => gr.gameIsFinished

    // Абстрактные члены, которые будут конкретизированы в NoFeedback или Feedback
    def gamePlayBuilder: GamePlayBuilder[F, Context, Guess, GuessResult]
    def terminal: GameTerminal[F, Guess, GuessResult]

    // implicit def gameStatus: GameStatus[GuessResult]

    lazy val gameService: GameService[F, Settings, Guess, GuessResult] =
      new GameService[F, Settings, Guess, GuessResult] {
        def createGame(s: Settings) = gameContextBuilder.buildContext(s) >>= gamePlayBuilder.buildGamePlay
      }
  }

  trait NoFeedback extends GuessGameApp {
    self: BaseGamePlay =>

    type GuessResult = domain.GuessResult[Guess]

    val gamePlayBuilder: GamePlayBuilder[F, Context, Guess, GuessResult] = baseGamePlayBuilder
    val terminal: GameTerminal[F, Guess, GuessResult] = baseTerminal
    implicit val gameStatus: GameStatus[GuessResult] = baseGameStatus
  }

  trait Feedback extends GuessGameApp {
    self: BaseGamePlay with IntGuess =>

    type FB = GuessNumberGameFeedback
    val guessAnalyzer: GuessAnalyzer[Guess, FB] = NumberGameGuessAnalyzer.make

    import GameShowInstances._
    import engine.feedback.domain.GuessResultWithFeedback.guessResultShow

    type GuessResult = GuessResultWithFeedback[domain.GuessResult[Guess], FB]

    lazy val gamePlayBuilder: GamePlayBuilder[F, Context, Guess, GuessResult] = {
      val feedbackProviderBuilder = (answer: Guess) => GuessFeedbackGenerator.make[F, Guess, FB](answer, guessAnalyzer)
      engine.service.feedback.GamePlayBuilder.make[F, Guess, domain.GuessResult[Guess], FB](baseGamePlayBuilder, feedbackProviderBuilder)
    }

    lazy val terminal: GameTerminal[F, Guess, GuessResult] =
      new GameTerminal[F, Guess, GuessResult] {
        def getNextGuess = baseTerminal.getNextGuess
        def showGuessResult(gr: GuessResult) = Console[F].println(gr.show)
      }

    implicit lazy val gameStatus: GameStatus[GuessResult] =
      (gr: GuessResult) => baseGameStatus.gameIsFinished(gr.guessResult)
  }

  object MyFInstance {
    type MyF[A] = StateT[IO, AppState[Int], A]

    // А вот теперь мы честно просим Cats дать нам инстансы. Без рекурсии!
    import cats.implicits._

    val monad: Monad[MyF] = implicitly[Monad[MyF]]
    val sync: Sync[MyF]   = implicitly[Sync[MyF]]
    val console: Console[MyF] = implicitly[Console[MyF]]
    val stateful: Stateful[MyF, AppState[Int]] =
      implicitly[Stateful[MyF, AppState[Int]]]
  }

  // 2. И теперь твой миксин-окружение выглядит чисто и лаконично:
  trait MyStateTEnvironment extends GuessGameApp with HasMonad {
    type F[A] = MyFInstance.MyF[A]

    // Просто отдаем ссылки на готовые, честно собранные инстансы
    override implicit lazy val F: Monad[F] = MyFInstance.monad
    implicit lazy val syncF: Sync[F]       = MyFInstance.sync
    implicit lazy val consoleF: Console[F] = MyFInstance.console
    implicit lazy val statefulF: Stateful[F, AppState[Int]] = MyFInstance.stateful
  }

//  trait MyMonadInstance extends HasMonad {
//    // Наш конкретный тип эффекта для этой сборки
//    type F[A] = StateT[IO, AppState[Int], A]
//
//    // 1. Монада для StateT
//    override implicit lazy val F: Monad[F] =
//      StateT.catsDataMonadForStateT[IO, AppState[Int]]
//
//    // 2. Sync для StateT строится через встроенный в Cats Effect объект Sync
//    // (Он сам знает, как обернуть IO, если импортирован cats.effect.instances.all._ или аналогичные)
//    implicit lazy val syncF: Sync[F] =
//      Sync.catsEffectSyncForStateT[IO, AppState[Int]]
//
//    // 3. Console для StateT строится аналогично через встроенную фабрику
//    implicit lazy val consoleF: Console[F] =
//      Console.catsEffectConsoleForStateT[IO, AppState[Int]]
//
//    // 4. Stateful для MTL
//    implicit lazy val statefulF: Stateful[F, AppState[Int]] =
//      cats.mtl.Stateful.catsMtlStatefulForStateT[IO, AppState[Int]]
//  }

//  val gameWithoutFeedback = new GuessGameApp
//    with NumberGameSettings
//    with IntGuess
//    with NumberGameSecretGenerator
//    with BaseGamePlay
//    with NoFeedback
//    with MyMonadInstance

  val gameWithFeedback = new GuessGameApp
    with BaseGamePlay
    with Feedback
    with NumberGameSettings
    with NumberGameSecretGenerator
    with IntGuess
    with MyStateTEnvironment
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
