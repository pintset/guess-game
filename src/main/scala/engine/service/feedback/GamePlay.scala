package engine.service.feedback

import cats._
import cats.implicits._
import engine.core.domain.GuessResult
import engine.service.core.GamePlay

object GamePlay {
  def make[F[_]: Monad, Guess](gamePlay: GamePlay[F, Guess], feedbackProvider: GuessFeedbackProvider[F, Guess]): GamePlay[F, Guess] = new GamePlay[F, Guess] {
    override def guess(guessVal: Guess): F[GuessResult[Guess]] =
      gamePlay.guess(guessVal)
        .flatTap { guessResult =>
          if (guessResult == GuessResult.AttemptsAvailable)
            // TODO Эта штука чем-то напоминает Order, или Eq кстати говоря. Тоже выдаёт больше меньше, но для
            // внутреннего использования. И равно тоже выдаёт.
            feedbackProvider.setFeedback(guessVal)
          else
            Monad[F].unit
        }
  }
}