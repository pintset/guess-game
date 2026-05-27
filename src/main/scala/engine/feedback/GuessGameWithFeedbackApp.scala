package engine.feedback

import cats.Monad
import engine.core.{GuessGameWithContextApp, domain}
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core
import engine.service.core.{GameContext, GameContextBuilder, GamePlay, GamePlayBuilder, GameService, GameSettings, GameStatus}
import engine.service.feedback.GuessFeedbackGenerator

//trait WithFeedback[F[_]] extends engine.core.GuessGameApp[F] {
//  type Feedback
//  //override type GuessResult = GuessResultWithFeedback[engine.core.GuessGameApp[F]#GuessResult, Feedback]
//  abstract override type GuessResult = GuessResultWithFeedback[super.GuessResult, Feedback]
//
////  override implicit val gameStatus: GameStatus[GuessResult] = new GameStatus[GuessResult] {
////    override def gameIsFinished(guessResult: GuessResult): Boolean =
////      self.gameStatus.gameIsFinished(guessResult.guessResult)
////  }
//}

//trait WithFeedback[F[_], Feedback] extends engine.core.GuessGameApp[F] {
//  // 1. Мы всё еще используем проекцию, чтобы знать, ЧТО мы оборачиваем
//  type OriginalResult = engine.core.GuessGameApp[F]#GuessResult
//
//  // 2. Переопределяем тип для ВСЕЙ апки
//  override type GuessResult = GuessResultWithFeedback[OriginalResult, Feedback]
//
//  // 3. Теперь оверрайдим метод.
//  // Внимание: сигнатура ДОЛЖНА использовать наше новое определение GuessResult
////  abstract override def gameService: GameService[F, Settings, Guess, GuessResult] = {
////    // Тут магия: мы достаем старый сервис.
////    // Но для Scala он всё еще возвращает "какой-то" GuessResult.
////    val original = super.gameService
////
////    new GameService[F, Settings, Guess, GuessResult] {
////      override def createGame(s: Settings): F[GamePlay[F, Guess, GuessResult]] = {
////        // Мы вызываем оригинал, который возвращает F[GamePlay[..., OriginalResult]]
////        // Нам нужно "поднять" его до F[GamePlay[..., GuessResult]]
//////        original.createGame(s).map { originalPlay =>
//////          wrapPlayWithFeedback(originalPlay)
//////        }
////
////        original.createGame(s)
////      }
////    }
////  }
//}

// TODO Разобраться до конца почему val
//abstract class GuessGameWithFeedbackApp[F[_], Feedback](val guessGameApp: GuessGameWithContextApp[F]) extends GuessGameWithContextApp[F] {
//  override implicit def F: Monad[F] = guessGameApp.F
//
//  override type Context = guessGameApp.Context
//  override type Settings = guessGameApp.Settings
//  override type Guess = guessGameApp.Guess
//  override type GuessResult = GuessResultWithFeedback[guessGameApp.GuessResult , Feedback]
//
//  override val gameSettings: GameSettings[F, Settings] = guessGameApp.gameSettings
//  override val gameContextBuilder: GameContextBuilder[F, Settings, Context] = guessGameApp.gameContextBuilder
//
////  override def gamePlayBuilder: GamePlayBuilder[F, Context, Guess, GuessResult] = ???
////  override val terminal: core.GameTerminal[F, Guess, GuessResult] = ???
//
//  override implicit val gameStatus: GameStatus[GuessResult] = new GameStatus[GuessResult] {
//    override def gameIsFinished(guessResult: GuessResult): Boolean =
//      guessGameApp.gameStatus.gameIsFinished(guessResult.guessResult)
//  }
//}

//trait GuessGameWithFeedbackApp[F[_], Feedback] extends GuessGameWithContextApp[F] {
//  val baseApp: GuessGameWithContextApp[F]
//
//  override implicit def F: Monad[F] = baseApp.F
//
//  override type Context = baseApp.Context
//  override type Settings = baseApp.Settings
//  override type Guess = baseApp.Guess
//
//  override type GuessResult = GuessResultWithFeedback[baseApp.GuessResult , Feedback]
//
//  override val gameSettings: GameSettings[F, Settings] = baseApp.gameSettings
//  override val gameContextBuilder: GameContextBuilder[F, Settings, Context] = baseApp.gameContextBuilder
//
//  //  override def gamePlayBuilder: GamePlayBuilder[F, Context, Guess, GuessResult] = ???
//  //  override val terminal: core.GameTerminal[F, Guess, GuessResult] = ???
//
//  override implicit val gameStatus: GameStatus[GuessResult] = new GameStatus[GuessResult] {
//    override def gameIsFinished(guessResult: GuessResult): Boolean =
//      baseApp.gameStatus.gameIsFinished(guessResult.guessResult)
//  }
//}

//type Feedback
//type Context = GameContext[Guess]
//
//// Определяем новый тип, не переопределяя родительский
//type OriginalGuessResult = GuessResult
//// type FeedbackGuessResult = GuessResultWithFeedback[GuessResult, Feedback]
//type FeedbackGuessResult = GuessResultWithFeedback[OriginalGuessResult, Feedback]
//
//// Переопределяем GuessResult через "мост"
//override type GuessResult = FeedbackGuessResult
//
//def feedbackProviderBuilder: Guess => GuessFeedbackGenerator[F, Guess, Feedback]
//
//override def gamePlayBuilder: GamePlayBuilder[F, Context, Guess, FeedbackGuessResult] =
//  engine.service.feedback.GamePlayBuilder.make[F, Guess, OriginalGuessResult, Feedback](super.gamePlayBuilder, feedbackProviderBuilder)
//
//override implicit val gameStatus: GameStatus[FeedbackGuessResult] = new GameStatus[GuessResult] {
//  override def gameIsFinished(guessResult: FeedbackGuessResult): Boolean = {
//    super.gameIsFinished(guessResult.guessResult)
//  }
//}
//
////  override val gamePlayBuilder: GamePlayBuilder[MyF[GT, *], Context, GT, GuessResultWithFeedback[domain.GuessResult[GT], Feedback]] = {
////    val feedbackProviderBuilder = (answer: Guess) => {
////      GuessFeedbackGenerator.make[MyF[Guess, *], Guess, Feedback](answer, guessAnalyzer)
////    }
////
////    engine.service.feedback.GamePlayBuilder.make(defaultGuessGameApp.gamePlayBuilder, feedbackProviderBuilder)
////  }
//
//
//// Предоставляем implicit конверсию если нужно
////  implicit def enrichGuessResult(result: GuessResult): GuessResultOps =
////    new GuessResultOps(result)
////
////  class GuessResultOps(val result: GuessResult) {
////    def original: super.GuessResult = result.original
////    def feedback: Feedback = result.feedback
////  }

// ПОСЛЕДНЯЯ РЕАЛИЗАЦИЯ

//abstract class GuessGameWithFeedbackApp[F[_], G, S, Feedback](val guessGameApp: GuessGameWithContextApp[F] { type Guess = G; type Settings = S }) extends GuessGameWithContextApp[F] {
//  override implicit def F: Monad[F] = guessGameApp.F
//
//  override type Guess    = G
//  override type Settings = S
//  override type Context  = guessGameApp.Context
//  override type GuessResult = GuessResultWithFeedback[guessGameApp.GuessResult, Feedback]
//
//  override val gameSettings: GameSettings[F, Settings] = guessGameApp.gameSettings
//  override val gameContextBuilder: GameContextBuilder[F, S, Context] = guessGameApp.gameContextBuilder
//
//  override implicit val gameStatus: GameStatus[GuessResult] = (res: GuessResult) =>
//    guessGameApp.gameStatus.gameIsFinished(res.guessResult)
//}