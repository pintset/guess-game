package game.number.standalone.app

import cats.{Eq, Show}
import cats.effect.kernel.Sync
import cats.effect.std.Console
import cats.mtl.Stateful
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.feedback.GuessAnalyzer
import game.number.standalone.app.Configuration.AppState

//class DefaultGuessGameAppWithFeedback[GS, GT, Feedback](
//                                                         val defaultGuessGameApp: DefaultGuessGameApp[GS, GT],
//                                                         guessAnalyzer: GuessAnalyzer[GT, Feedback])(implicit val S: Show[GuessResultWithFeedback[domain.GuessResult[GT], Feedback]]) extends engine.core.GuessGameApp[MyF[GT, *]] {
//  override implicit def F: Monad[MyF[GT, *]] = defaultGuessGameApp.F
//
//  override type Settings = defaultGuessGameApp.Settings
//  override type Guess = defaultGuessGameApp.Guess
//  override type GuessResult = GuessResultWithFeedback[defaultGuessGameApp.GuessResult, Feedback]
//
//  override val gameSettings: GameSettings[MyF[Guess, *], Settings] =
//    defaultGuessGameApp.gameSettings
//
//  override val gameService: GameService[MyF[Guess, *], Settings, Guess, GuessResult] = {
//    val gamePlayBuilder = {
//      val feedbackProviderBuilder = (answer: Guess) => {
//        GuessFeedbackGenerator.make[MyF[Guess, *], Guess, Feedback](answer, guessAnalyzer)
//      }
//
//      engine.service.feedback.GamePlayBuilder.make(defaultGuessGameApp.gamePlayBuilder, feedbackProviderBuilder)
//    }
//
//    GameService.make(defaultGuessGameApp.gameContextBuilder, gamePlayBuilder)
//  }
//
//  override def terminal: core.GameTerminal[MyF[GT, *], Guess, GuessResult] =
//    core.GameTerminal.make[MyF[Guess, *], Guess, GuessResult](defaultGuessGameApp.parser)
//
//  override implicit val gameStatus: GameStatus[GuessResult] = new GameStatus[GuessResult] {
//    override def gameIsFinished(guessResult: GuessResult): Boolean =
//      defaultGuessGameApp.gameStatus.gameIsFinished(guessResult.guessResult)
//  }
//}

//abstract class GuessGameAppWithFeedback[F[_]: Sync: Console: Stateful[*[_], AppState[GT]], GT: Eq, Feedback] extends GuessGameApp[F, GT] {
//  override type GuessResult = GuessGameApp[F, GT]#GuessResult
//
//  implicit def guessAnalyzer: GuessAnalyzer[Guess, Feedback]
//  //implicit val S: Show[GuessResultWithFeedback[domain.GuessResult[GT], Feedback]
//
//}
