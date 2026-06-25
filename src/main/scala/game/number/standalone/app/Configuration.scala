package game.number.standalone.app

import cats.{Eq, Monad, Show}
import cats.effect._
import cats.data.StateT
import cats.effect.std.Console
import cats.implicits.toShow
import cats.mtl.{Ask, Stateful}
import engine.core.GuessGameWithContextApp.Aux
import engine.core.domain.GuessResult
import engine.core.syntax.StatefulOps
import engine.core.{GuessGameApp, GuessGameWithContextApp, domain}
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

  object GenericGuessGameApp {
    def make[F[_] : Stateful[*[_], GamePlayState[G]]: Sync, S, G](
      settings: GameSettings[F, S],
      secretGenerator: GameSecretGenerator[F, S, G]
    )(implicit guessEq: Eq[G]): GuessGameWithContextApp.Aux[F, S, G, domain.GuessResult[G], GameContext[G]] = new GuessGameWithContextApp[F] {
      type Settings = S
      type Guess = G
      type GuessResult = domain.GuessResult[Guess]
      type Context = GameContext[Guess]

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

  // trait NumberGameProtocol extends GameProtocolWithSpecificResult[GuessNumberGameSettings, Int]

//  val numberGuessGameApp =
//    GenericGuessGameApp.make[MyF[Int, *], GuessNumberGameSettings, Int](NumberGameSettings.make, NumberGameSecretGenerator.make)

  // Можно вот так а не так как выше
  val numberGuessGameApp =
    GenericGuessGameApp.make(NumberGameSettings.make[MyF[Int, *]], NumberGameSecretGenerator.make[MyF[Int, *]])

//  object GuessGameWithSpecificContextApp {
//    type Aux[F[_]] = GuessGameWithContextApp[F] {
//      type Context = GameContext[Guess]
//    }
//  }

  object GenericGuessGameWithFeedbackApp {
    // TODO .withFeedback
    // И вот это работает
    // def make[F[_]: Stateful[*[_], GamePlayState[baseApp.Guess]]: Sync, FB](baseApp: GuessGameWithSpecificContextApp.Aux[F])(
    // И вот это работает
    def make[F[_]: Stateful[*[_], GamePlayState[baseApp.Guess]]: Sync, FB](baseApp: GuessGameWithContextApp[F] { type Context = GameContext[Guess] })(
      guessAnalyzer: GuessAnalyzer[baseApp.Guess, FB]
    ): GuessGameWithContextApp.Aux[F, baseApp.Settings, baseApp.Guess, GuessResultWithFeedback[baseApp.GuessResult, FB], GameContext[baseApp.Guess]] = new GuessGameWithContextApp[F] {
      type Settings = baseApp.Settings
      type Guess = baseApp.Guess
      type GuessResult = GuessResultWithFeedback[baseApp.GuessResult, FB]
      type Context = GameContext[baseApp.Guess]

      implicit val F: Monad[F] = implicitly

      val gameSettings: GameSettings[F, Settings] =
        baseApp.gameSettings

      val gameContextBuilder: GameContextBuilder[F, Settings, Context] =
        baseApp.gameContextBuilder

      val gamePlayBuilder: GamePlayBuilder[F, Guess, GuessResult, Context] = {
        implicit val gamePlayState: Ask[F, GamePlayState[Guess]] = Stateful[F, GamePlayState[Guess]].toAsk
        engine.service.feedback.GamePlayBuilder.make[F, Guess, baseApp.GuessResult, FB](baseApp.gamePlayBuilder, guessAnalyzer)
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

//  implicit def guessResultShow[G, FB](implicit guessResult: Show[domain.GuessResult[G]], fbShow: Show[FB]): Show[GuessResultWithFeedback[domain.GuessResult[G], FB]] = Show.show { result =>
//    val feedback = fbShow.show(result.feedback)
//    if (feedback == "") result.guessResult.show
//    else feedback
//  }


//  val app =
//    GenericGuessGameWithFeedbackApp.make[MyF[Int, *], NumberGameProtocol, Option[GuessNumberGameFeedback]](numberGuessGameApp, NumberGameGuessAnalyzer.make)

  val app =
    GenericGuessGameWithFeedbackApp.make(numberGuessGameApp)(NumberGameGuessAnalyzer.make)

  val guessParser: GuessParser[Int] = _.toInt
  // Так тоже можно
  // val terminal: GameTerminal[MyF[Int, *], app.Guess, app.GuessResult] = GameTerminal.make(guessParser)
  // val terminal = GameTerminal2.make[MyF[Int, *], GameProtocolWithFeedback[NumberGameProtocol, Option[GuessNumberGameFeedback]]](guessParser)

  // Тут идея в том, что на вход должен поступить обычный Show (Show[GuessNumberGameFeedback]) а выйти на выход должен
  // Show[Option[GuessNumberGameFeedback]]
  implicit def optionShow[A](implicit s: Show[A]): Show[Option[A]] = Show.show {
    case None => ""
    case Some(a) => s.show(a)
  }

  implicit def guessResultShow[A]: Show[GuessResult[A]] = Show.show {
    case GuessResult.AttemptsAvailable => ""
    case GuessResult.GameFinished(gameResultShow) => gameResultShow.show
  }

  implicit def guessResultShowWithFB[G, FB](implicit guessResult: Show[domain.GuessResult[G]], fbShow: Show[FB]): Show[GuessResultWithFeedback[domain.GuessResult[G], FB]] = Show.show { result =>
    val feedback = fbShow.show(result.feedback)
    if (feedback == "") result.guessResult.show
    else feedback
  }

  // Show[GuessResultWithFeedback[domain.GuessResult[app.Guess], Option[GuessNumberGameFeedback]]]
  val terminal: GameTerminal[MyF[Int, *], Int, GuessResultWithFeedback[GuessResult[Int], Option[GuessNumberGameFeedback]]] = GameTerminal.make(guessParser)

  // val terminal = GameTerminal.makeFromApp(numberGuessGameWithFeedbackApp)(_.toInt)
  //  val numberGuessGameWithFeedbackApp =
  //    GenericGuessGameWithFeedbackApp.make(numberGuessGameApp)(NumberGameGuessAnalyzer.make)
}