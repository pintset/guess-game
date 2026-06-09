package game.number.standalone.app

import cats.{Eq, Monad, Show}
import cats.effect._
import cats.data.StateT
import cats.effect.std.Console
import cats.implicits.toShow
import cats.mtl.Stateful
import engine.core.syntax.StatefulOps
import engine.core.{GuessGameWithContextApp, domain}
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core
import engine.service.core.GamePlay.GamePlayState
import engine.service.core.{GameContextBuilder, GamePlayBuilder, GameSecretGenerator, GameSettings, GameStatus, GuessParser, GameContext}
import engine.service.core.GameSession.GameSessionState
import engine.service.feedback.{GuessAnalyzer, GuessFeedbackGenerator}
import game.number.standalone.app.config.GameShowInstances
import game.number.standalone.service.{NumberGameGuessAnalyzer, NumberGameSecretGenerator, NumberGameSettings}

object Configuration {
  // Migrate answer to some internal ReaderT
  case class AppState[G](gamePlayState: GamePlayState[G])
  object AppState {
    // TODO Lower does not look good in here. Techinically, for concurrent impl, it should be gameid -> Feedback)
    // answer тоже должен в конечном счёте принадлежать стейту
    def empty[G]: AppState[G] = AppState(GamePlayState.initial[G])
  }

  // Он будет не спесифик, потому что у тебя Guess не определено. Какой Guess, тебя не интересует кстати говоря
  abstract class GenericGuessGameAppWithSpecificContext[F[_]] extends GuessGameWithContextApp[F] {
    type Context = GameContext[Guess]
  }

  object GenericGuessGameApp {
    def make[F[_]: Stateful[*[_], AppState[G]] : Sync : Console, S, G: Eq](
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

      val gamePlayBuilder: GamePlayBuilder[F, Context, Guess, GuessResult] = {
        implicit val gamesState: Stateful[F, GamePlayState[Guess]] = Stateful[F, AppState[Guess]].zoom(_.gamePlayState) { (appState, newGamePlayState) =>
          appState.copy(gamePlayState = newGamePlayState)
        }

        core.GamePlayBuilder.make
      }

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
    def make[F[_] : Sync : Console, FB](baseApp: GenericGuessGameAppWithSpecificContext[F])(
      guessAnalyzer: GuessAnalyzer[baseApp.Guess, baseApp.GuessResult, FB]
    )(implicit fbShow: Show[FB]): GenericGuessGameAppWithSpecificContext[F] = new GenericGuessGameAppWithSpecificContext[F] {
      type Settings = baseApp.Settings
      type Guess = baseApp.Guess
      // type Context     = baseApp.Context
      type GuessResult = GuessResultWithFeedback[baseApp.GuessResult, FB]

      implicit val F: Monad[F] = implicitly

      val gameSettings: GameSettings[F, Settings] = baseApp.gameSettings

      val gameContextBuilder: GameContextBuilder[F, Settings, Context] = baseApp.gameContextBuilder

      val gamePlayBuilder: GamePlayBuilder[F, Context, Guess, GuessResult] = {
        val feedbackProviderBuilder = (answer: Guess) => {
          GuessFeedbackGenerator.make(answer, guessAnalyzer)
        }

        engine.service.feedback.GamePlayBuilder.make[F, Guess, baseApp.GuessResult, FB](baseApp.gamePlayBuilder, feedbackProviderBuilder)
      }

      val terminal: core.GameTerminal[F, Guess, GuessResult] = new core.GameTerminal[F, Guess, GuessResult] {
        def getNextGuess: F[Guess] = baseApp.terminal.getNextGuess

        def showGuessResult(guessResult: GuessResult): F[Unit] =
          guessResult.feedback
            .map { feedback =>
              Console[F].println(feedback.show)
            }
            .getOrElse {
              baseApp.terminal.showGuessResult(guessResult.guessResult)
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
  type MyF[G, A] = StateT[IO, AppState[G], A]

  import GameShowInstances._

  val numberGuessGameWithFeedbackApp: GenericGuessGameAppWithSpecificContext[MyF[Int, *]] =
    GenericGuessGameWithFeedbackApp.make(numberGuessGameApp)(NumberGameGuessAnalyzer.make)
  //  val numberGuessGameWithFeedbackApp =
  //    GenericGuessGameWithFeedbackApp.make(numberGuessGameApp)(NumberGameGuessAnalyzer.make)
}