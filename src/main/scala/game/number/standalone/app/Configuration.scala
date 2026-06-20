package game.number.standalone.app

import cats.{Eq, Monad, Show}
import cats.effect._
import cats.data.StateT
import cats.effect.std.Console
import cats.implicits.{catsSyntaxFlatMapOps, toShow}
import cats.mtl.{Ask, Stateful}
import engine.core.domain.GuessResult
import engine.core.syntax.StatefulOps
import engine.core.{GameModule, GameModuleWithContext, GuessGameApp, GuessGameWithContextApp, domain}
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core
import engine.service.core.GamePlay.GamePlayState
import engine.service.core.{GameContext, GameContextBuilder, GamePlay, GamePlayBuilder, GameSecretGenerator, GameSettings, GameStatus, GameTerminal, GuessParser}
import engine.service.core.GameSession.GameSessionState
import engine.service.feedback.GuessAnalyzer
import game.number.standalone.app.config.GameShowInstances
import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
import game.number.standalone.service.{NumberGameGuessAnalyzer, NumberGameSecretGenerator, NumberGameSettings}

object Configuration {
//  // Migrate answer to some internal ReaderT
//  case class AppState[G](gamePlayState: GamePlayState[G])
//  object AppState {
//    // TODO Lower does not look good in here. Techinically, for concurrent impl, it should be gameid -> Feedback)
//    // answer тоже должен в конечном счёте принадлежать стейту
//    def empty[G]: AppState[G] = AppState(GamePlayState.initial[G])
//  }

  // Он будет не спесифик, потому что у тебя Guess не определено. Какой Guess, тебя не интересует кстати говоря
//  trait GameModuleWithGenericResult extends GameModule {
//    type GuessResult = domain.GuessResult[Guess]
//  }
//
//  trait GameModuleWithSpecificContext extends GameModuleWithContext {
//    type Context = GameContext[Guess]
//  }

  trait GameModuleWithGenericResult[G] extends GameModule {
    type Guess = G
    type GuessResult = domain.GuessResult[Guess]
  }

  trait GameModuleWithSpecificContext[G] extends GameModuleWithContext {
    type Guess = G
    type Context = GameContext[Guess]
  }

//  abstract class GenericGuessGameAppWithSpecificContext[F[_], M <: GameModuleWithContext] extends GuessGameWithContextApp[F, M] {
//    type Context = GameContext[M#Guess]
//  }

  implicit def guessResultShow[A]: Show[GuessResult[A]] = Show.show {
    case GuessResult.AttemptsAvailable => ""
    case GuessResult.GameFinished(gameResultShow) => gameResultShow.show
  }

  implicit def optionShow[A](implicit s: Show[A]): Show[Option[A]] = Show.show {
    case None => ""
    case Some(a) => s.show(a)
  }

  object GenericGuessGameApp {
    def make[F[_]: Stateful[*[_], GamePlayState[M#Guess]] : Sync, M <: GameModuleWithSpecificContext[G] with GameModuleWithGenericResult[G], G: Eq](
      settings: GameSettings[F, M#Settings],
      secretGenerator: GameSecretGenerator[F, M#Settings, M#Guess]
    ): GuessGameWithContextApp[F, M] = new GuessGameWithContextApp[F, M] {
      implicit def F: Monad[F] = implicitly

      val gameSettings: GameSettings[F, Settings] = settings

      val gameContextBuilder: GameContextBuilder[F, Settings, Context] =
        GameContextBuilder.make(secretGenerator)

      val gamePlayBuilder: GamePlayBuilder[F, Guess, GuessResult, Context] =
        core.GamePlayBuilder.make

      implicit val gameStatus: GameStatus[GuessResult] = new GameStatus[GuessResult] {
        override def gameIsFinished(guessResult: GuessResult): Boolean =
          guessResult.gameIsFinished
      }
    }
  }

  // TODO Guess нужен для analyzer ниже (Feedback) а GuessResult — для Show. Если я найду возможность это как-то переупаковать,
  // TODO чтобы входных параметров было меньше. То можно будет убрать type Guess и type GuessResult
  // TODO Убирать их нужно в том числе выше в make.
//  val numberGuessGameApp: GenericGuessGameAppWithSpecificContext[MyF[Int, *]] { type Guess = Int; type GuessResult = domain.GuessResult[Guess] } =
//    GenericGuessGameApp.make(NumberGameSettings.make, NumberGameSecretGenerator.make)

  trait NumberGameModule extends GameModule {
    type Settings = GuessNumberGameSettings
  }

  trait GenericNumberGameModule extends NumberGameModule with GameModuleWithSpecificContext[Int] with GameModuleWithGenericResult[Int]

  val numberGuessGameApp =
    GenericGuessGameApp.make[MyF[Int, *], GenericNumberGameModule, Int](NumberGameSettings.make, NumberGameSecretGenerator.make)

//  trait FeedbackModule[M <: GameModuleWithContext, FB] extends GameModuleWithContext {
//    type Settings = M#Settings
//    type Guess = M#Guess
//
//    type GuessResult =
//      GuessResultWithFeedback[M#GuessResult, FB]
//
//    type Context = M#Context
//  }

  type WithFeedback[M <: GameModuleWithContext, FB] =
    GameModuleWithContext {
      type Settings = M#Settings
      type Guess = M#Guess
      type Context = M#Context
      type GuessResult =
        GuessResultWithFeedback[M#GuessResult, FB]
    }

  object GenericGuessGameWithFeedbackApp {
    // TODO .withFeedback
    def make[F[_]: Stateful[*[_], GamePlayState[G]]: Sync, M <: GameModuleWithSpecificContext[G], G, FB](
      baseApp: GuessGameWithContextApp[F, M],
      guessAnalyzer: GuessAnalyzer[G, FB]
    ): GuessGameWithContextApp[F, WithFeedback[M, FB]] = new GuessGameWithContextApp[F, WithFeedback[M, FB]] {
      implicit val F: Monad[F] = implicitly

      val gameSettings: GameSettings[F, Settings] = baseApp.gameSettings

      val gameContextBuilder: GameContextBuilder[F, Settings, Context] = baseApp.gameContextBuilder

      val gamePlayBuilder: GamePlayBuilder[F, Guess, GuessResultWithFeedback[M#GuessResult, FB], GameContext[Guess]] = {
        implicit val gamePlayState: Ask[F, GamePlayState[Guess]] = Stateful[F, GamePlayState[Guess]].toAsk
        engine.service.feedback.GamePlayBuilder.make[F, baseApp.Guess, baseApp.GuessResult, FB](baseApp.gamePlayBuilder, guessAnalyzer)
      }

      implicit val gameStatus: GameStatus[GuessResultWithFeedback[M#GuessResult, FB]] = new GameStatus[GuessResultWithFeedback[M#GuessResult, FB]] {
        override def gameIsFinished(guessResult: GuessResultWithFeedback[M#GuessResult, FB]): Boolean =
          baseApp.gameStatus.gameIsFinished(guessResult.guessResult)
      }
    }
  }

  // type Feedback = GuessNumberGameFeedback

  // Пришлось добавить сеттинги в стейт
  // Нужно будет подумать, можно ли это обойти как-то.
  type MyF[G, A] = StateT[IO, GamePlayState[G], A]

  import GameShowInstances._

  implicit def guessResultShow[G, FB](implicit guessResult: Show[domain.GuessResult[G]], fbShow: Show[FB]): Show[GuessResultWithFeedback[domain.GuessResult[G], FB]] = Show.show { result =>
    val feedback = fbShow.show(result.feedback)
    if (feedback == "") result.guessResult.show
    else feedback
  }

  val app =
    GenericGuessGameWithFeedbackApp.make[MyF[Int, *], GenericNumberGameModule, Int, Option[GuessNumberGameFeedback]](numberGuessGameApp, NumberGameGuessAnalyzer.make)

  val guessParser: GuessParser[Int] = _.toInt
  // Так тоже можно
  // val terminal: GameTerminal[MyF[Int, *], app.Guess, app.GuessResult] = GameTerminal.make(guessParser)
  val terminal = GameTerminal.makeFromModule[MyF[Int, *], GenericNumberGameModule](guessParser)

  // val terminal = GameTerminal.makeFromApp(numberGuessGameWithFeedbackApp)(_.toInt)
  //  val numberGuessGameWithFeedbackApp =
  //    GenericGuessGameWithFeedbackApp.make(numberGuessGameApp)(NumberGameGuessAnalyzer.make)
}