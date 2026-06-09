package engine.service.feedback

import cats._
import cats.implicits._
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core.GamePlay

object GamePlay {
  def make[F[_]: Monad, Guess, GuessResult, GFeedback](gamePlay: GamePlay[F, Guess, GuessResult], feedbackProvider: GuessFeedbackGenerator[F, Guess, GuessResult, GFeedback]): GamePlay[F, Guess, GuessResultWithFeedback[GuessResult, GFeedback]] = new GamePlay[F, Guess, GuessResultWithFeedback[GuessResult, GFeedback]] {
    override def makeGuess(guess: Guess): F[GuessResultWithFeedback[GuessResult, GFeedback]] =
      gamePlay.makeGuess(guess)
        .flatMap { guessResult =>
          // TODO Эта штука чем-то напоминает Order, или Eq кстати говоря. Тоже выдаёт больше меньше, но для
          // внутреннего использования. И равно тоже выдаёт.
          feedbackProvider.generateFeedback(guess, guessResult).map { feedback =>
            GuessResultWithFeedback(guessResult, feedback)
          }
        }
  }
}