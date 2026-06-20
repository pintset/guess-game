package game.number.standalone.app

import cats.{Eq, Monad, Show}
import cats.effect._
import cats.data.StateT
import cats.effect.std.Console
import cats.implicits.{catsSyntaxFlatMapOps, toShow}
import cats.mtl.{Ask, Stateful}
import engine.core.domain.GuessResult
import engine.core.syntax.StatefulOps
import engine.core.{GameProtocol, GuessGameApp, GuessGameWithContextApp, domain}
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core
import engine.service.core.GamePlay.GamePlayState
import engine.service.core.{GameContext, GameContextBuilder, GamePlay, GamePlayBuilder, GameSecretGenerator, GameSettings, GameStatus, GameTerminal, GameTerminal2, GuessParser}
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

//  trait GameProtocolWithGenericResult extends GameProtocol {
//    type GuessResult = domain.GuessResult[Guess]
//  }

//  trait GameProtocolWithSpecificContext extends GameProtocolWithContext {
//    type Context = GameContext[Guess]
//  }

  // trait GenericGameProtocol extends GameProtocol with GameProtocolWithGenericResult with GameModuleWithSpecificContext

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

  trait GameProtocolWithSpecificContext[F[_], P <: GameProtocol] extends GuessGameWithContextApp[F, P] {
    type Context = GameContext[P#Guess]
  }

//  trait GameProtocolWithSpecificContext extends GameProtocolWithContext {
//    type Context = GameContext[Guess]
//  }

  trait GameProtocolWithSpecificResult extends GameProtocol {
    type GuessResult = domain.GuessResult[Guess]
  }

  object GenericGuessGameApp {
    def make[F[_] : Stateful[*[_], GamePlayState[P#Guess]] : Sync, P <: GameProtocolWithSpecificResult ](
      settings: GameSettings[F, P#Settings],
      secretGenerator: GameSecretGenerator[F, P#Settings, P#Guess]
    )(implicit guessEq: Eq[P#Guess]): GameProtocolWithSpecificContext[F, P] = new GameProtocolWithSpecificContext[F, P] {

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

  trait NumberGameProtocol extends GameProtocolWithSpecificResult {
    type Settings = GuessNumberGameSettings
    type Guess = Int
  }

  val numberGuessGameApp =
    GenericGuessGameApp.make[MyF[Int, *], NumberGameProtocol](NumberGameSettings.make, NumberGameSecretGenerator.make)

//  trait FeedbackModule[M <: GameModuleWithContext, FB] extends GameModuleWithContext {
//    type Settings = M#Settings
//    type Guess = M#Guess
//
//    type GuessResult =
//      GuessResultWithFeedback[M#GuessResult, FB]
//
//    type Context = M#Context
//  }

  trait GameProtocolWithFeedback[P <: GameProtocol, FB] extends GameProtocol {
    type Settings = P#Settings
    type Guess = P#Guess
    type GuessResult =
      GuessResultWithFeedback[P#GuessResult, FB]
  }

  object GenericGuessGameWithFeedbackApp {
    // TODO .withFeedback
    def make[F[_]: Stateful[*[_], GamePlayState[P#Guess]]: Sync, P <: GameProtocol, FB](
      baseApp: GameProtocolWithSpecificContext[F, P],
      guessAnalyzer: GuessAnalyzer[P#Guess, FB]
    ): GameProtocolWithSpecificContext[F, GameProtocolWithFeedback[P, FB]] = new GameProtocolWithSpecificContext[F, GameProtocolWithFeedback[P, FB]] {
      implicit val F: Monad[F] = implicitly

      val gameSettings: GameSettings[F, Settings] =
        baseApp.gameSettings

      val gameContextBuilder: GameContextBuilder[F, Settings, GameContext[P#Guess]] =
        baseApp.gameContextBuilder

      val gamePlayBuilder: GamePlayBuilder[F, Guess, GuessResult, GameContext[P#Guess]] = {
        implicit val gamePlayState: Ask[F, GamePlayState[Guess]] = Stateful[F, GamePlayState[Guess]].toAsk
        engine.service.feedback.GamePlayBuilder.make[F, Guess, P#GuessResult, FB](baseApp.gamePlayBuilder, guessAnalyzer)
      }

      implicit val gameStatus: GameStatus[GuessResult] = new GameStatus[GuessResult] {
        override def gameIsFinished(guessResult: GuessResult): Boolean =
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
    GenericGuessGameWithFeedbackApp.make[MyF[Int, *], NumberGameProtocol, Option[GuessNumberGameFeedback]](numberGuessGameApp, NumberGameGuessAnalyzer.make)

  val guessParser: GuessParser[Int] = _.toInt
  // Так тоже можно
  // val terminal: GameTerminal[MyF[Int, *], app.Guess, app.GuessResult] = GameTerminal.make(guessParser)
  val terminal = GameTerminal2.make[MyF[Int, *], GameProtocolWithFeedback[NumberGameProtocol, Option[GuessNumberGameFeedback]]](guessParser)

  // val terminal = GameTerminal.makeFromApp(numberGuessGameWithFeedbackApp)(_.toInt)
  //  val numberGuessGameWithFeedbackApp =
  //    GenericGuessGameWithFeedbackApp.make(numberGuessGameApp)(NumberGameGuessAnalyzer.make)
}