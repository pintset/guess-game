package engine.service.feedback

import cats._
import cats.implicits._
import cats.mtl.Ask
import engine.service.core.GamePlay
import engine.service.core.GamePlay.GamePlayState

// TODO Это всётаки будет не GamePlay я думаю
object GamePlay {
//  def make[F[_]: Monad, Guess, GuessResult, GFeedback](gamePlay: GamePlay[F, Guess, GuessResult], feedbackProvider: GuessFeedbackGenerator[F, Guess, GuessResult, GFeedback]): GamePlay[F, Guess, GuessResultWithFeedback[GuessResult, GFeedback]] = new GamePlay[F, Guess, GuessResultWithFeedback[GuessResult, GFeedback]] {
//    override def makeGuess(guess: Guess): F[GuessResultWithFeedback[GuessResult, GFeedback]] =
//      gamePlay.makeGuess(guess)
//        .flatMap { guessResult =>
//          // TODO Эта штука чем-то напоминает Order, или Eq кстати говоря. Тоже выдаёт больше меньше, но для
//          // внутреннего использования. И равно тоже выдаёт.
//          feedbackProvider.generateFeedback(guess, guessResult).map { feedback =>
//            GuessResultWithFeedback(guessResult, feedback)
//          }
//        }
//  }

//    def make[F[_]: FlatMap: Stateful[*[_], GamePlayState[Guess]], Guess: Eq](answer: Guess): GamePlay[F, Guess, GuessResult[Guess]] = new GamePlay[F, Guess, GuessResult[Guess]] {
//      def makeGuess(guess: Guess): F[GuessResult[Guess]] = {
//        def evalGuessResult(gamePlayState: GamePlayState[Guess]): GuessResult[Guess] =
//          if (answer === guess)
//            GuessResult.GameFinished(GameResult.Won)
//          else if (gamePlayState.attemptsLeft == 0)
//            GuessResult.GameFinished(GameResult.Lost(answer))
//          else
//            GuessResult.AttemptsAvailable
//
//        for {
//          guessResult <- Stateful.inspect(evalGuessResult)
//          _ <- Stateful.modify[F, GamePlayState[Guess]](_.addGuess(guess))
//        } yield guessResult
//      }
//    }

  // TODO По хорошему Snapshot или view хочется чтобы кто-то другой возвращал
  // Потому что я здесь получаю дополнительный тип R, и больше никаких профитов.
  // Ещё было можно было бы держать GameView или GameSnapshot глобальным. Т.е. он должен быть читаем всеми, но
  // писаться должен только GamePlay
//  def make[F[_]: Monad, G, R, FB](answer: G, analyzer: GuessAnalyzer[G, GamePlayState[G], FB], gamePlay: GamePlay[F, G, R, GamePlayState[G]]): GamePlay[F, G, FB, GamePlayState[G]] = new GamePlay[F, G, FB, GamePlayState[G]] {
//    def makeGuess(guess: G): F[FB] =
//      gamePlay.snapshot.map { snapshot =>
//        analyzer.analyze(guess, answer, snapshot)
//      }
//
//    // TODO Should not be empty
//    def snapshot: F[GamePlayState[G]] =
//      GamePlayState.initial[G].pure[F]
//  }
}