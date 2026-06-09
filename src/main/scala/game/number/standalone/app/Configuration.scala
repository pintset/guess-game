package game.number.standalone.app

import cats.{Eq, Monad, Show}
import cats.effect._
import cats.data.StateT
import cats.effect.std.Console
import cats.implicits.{catsSyntaxFlatMapOps, toShow}
import cats.mtl.{Ask, Stateful}
import engine.core.domain.GuessResult
import engine.core.syntax.StatefulOps
import engine.core.{GuessGameWithContextApp, domain}
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core
import engine.service.core.GamePlay.GamePlayState
import engine.service.core.{GameContext, GameContextBuilder, GamePlay, GamePlayBuilder, GameSecretGenerator, GameSettings, GameStatus, GuessParser}
import engine.service.core.GameSession.GameSessionState
import engine.service.feedback.GuessAnalyzer
import game.number.standalone.app.config.GameShowInstances
import game.number.standalone.model.domain.GuessNumberGameFeedback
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
  abstract class GenericGuessGameAppWithSpecificContext[F[_]] extends GuessGameWithContextApp[F] {
    type Context = GameContext[Guess]
  }

  implicit def guessResultShow[A]: Show[GuessResult[A]] = Show.show {
    case GuessResult.AttemptsAvailable => ""
    case GuessResult.GameFinished(gameResultShow) => gameResultShow.show
  }

  implicit def optionShow[A](implicit s: Show[A]): Show[Option[A]] = Show.show {
    case None => ""
    case Some(a) => s.show(a)
  }

  object GenericGuessGameApp {
    def make[F[_]: Stateful[*[_], GamePlayState[G]] : Sync : Console, S, G: Eq](
                                                                             parser: String => G,
                                                                             settings: GameSettings[F, S],
                                                                             secretGenerator: GameSecretGenerator[F, G, S]
                                                                           ): GenericGuessGameAppWithSpecificContext[F] { type Guess = G; type GuessResult = domain.GuessResult[Guess] } = new GenericGuessGameAppWithSpecificContext[F] {

      type Settings = S
      type Guess = G
      type GuessResult = domain.GuessResult[Guess]

      implicit def F: Monad[F] = implicitly

      val gameSettings: GameSettings[F, Settings] = settings

      val gameContextBuilder: GameContextBuilder[F, Settings, Context] =
        GameContextBuilder.make(secretGenerator)

      val gamePlayBuilder: GamePlayBuilder[F, Context, Guess, GuessResult] =
        core.GamePlayBuilder.make

      implicit val guessParser: GuessParser[Guess] = parser(_)

      val terminal: core.GameTerminal[F, Guess, GuessResult] =
        core.GameTerminal.make

      implicit val gameStatus: GameStatus[GuessResult] = new GameStatus[GuessResult] {
        override def gameIsFinished(guessResult: GuessResult): Boolean =
          guessResult.gameIsFinished
      }
    }
  }

  // TODO Guess нужен для analyzer ниже (Feedback) а GuessResult — для Show. Если я найду возможность это как-то переупаковать,
  // TODO чтобы входных параметров было меньше. То можно будет убрать type Guess и type GuessResult
  // TODO Убирать их нужно в том числе выше в make.
  val numberGuessGameApp: GenericGuessGameAppWithSpecificContext[MyF[Int, *]] { type Guess = Int; type GuessResult = domain.GuessResult[Guess] } =
    GenericGuessGameApp.make(_.toInt, NumberGameSettings.make, NumberGameSecretGenerator.make)

  object GenericGuessGameWithFeedbackApp {
    // TODO .withFeedback
    def make[F[_]: Stateful[*[_], GamePlayState[baseApp.Guess]]: Sync: Console, FB](baseApp: GenericGuessGameAppWithSpecificContext[F])(
      guessAnalyzer: GuessAnalyzer[baseApp.Guess, FB]
    )(implicit fbShow: Show[FB]): GenericGuessGameAppWithSpecificContext[F] = new GenericGuessGameAppWithSpecificContext[F] {
      type Settings = baseApp.Settings
      type Guess = baseApp.Guess
      // type Context     = baseApp.Context
      type GuessResult = GuessResultWithFeedback[baseApp.GuessResult, FB]

      implicit val F: Monad[F] = implicitly

      val gameSettings: GameSettings[F, Settings] = baseApp.gameSettings

      val gameContextBuilder: GameContextBuilder[F, Settings, Context] = baseApp.gameContextBuilder

      val gamePlayBuilder: GamePlayBuilder[F, Context, Guess, GuessResult] = {
        implicit val gamePlayState: Ask[F, GamePlayState[baseApp.Guess]] = Stateful[F, GamePlayState[baseApp.Guess]].toAsk
        engine.service.feedback.GamePlayBuilder.make[F, Guess, baseApp.GuessResult, FB](baseApp.gamePlayBuilder, guessAnalyzer)
      }

      val terminal: core.GameTerminal[F, Guess, GuessResult] = new core.GameTerminal[F, Guess, GuessResult] {
        override def getNextGuess: F[Guess] = baseApp.terminal.getNextGuess

        override def showGuessResult(guessResult: GuessResult): F[Unit] = {
          val feedback = fbShow.show(guessResult.feedback)
          if (feedback == "")
            baseApp.terminal.showGuessResult(guessResult.guessResult)
          else
            Console[F].println(feedback)
        }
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

  val numberGuessGameWithFeedbackApp: GenericGuessGameAppWithSpecificContext[MyF[Int, *]] =
    GenericGuessGameWithFeedbackApp.make(numberGuessGameApp)(NumberGameGuessAnalyzer.make)
  //  val numberGuessGameWithFeedbackApp =
  //    GenericGuessGameWithFeedbackApp.make(numberGuessGameApp)(NumberGameGuessAnalyzer.make)
}