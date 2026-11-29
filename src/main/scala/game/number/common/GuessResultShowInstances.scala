package game.number.common

import cats.Show
import cats.implicits.toShow
import engine.core.domain.result
import result.GuessResult
import engine.feedback.domain.result.GuessResultWithFeedback
import game.number.domain.NumberGameFeedback

object GuessResultShowInstances {
  implicit def optionShow[A](implicit s: Show[A]): Show[Option[A]] = Show.show {
    case None    => ""
    case Some(a) => s.show(a)
  }

  implicit def guessResultShow[A: Show]: Show[GuessResult[A]] = Show.show {
    case GuessResult.AttemptsAvailable            => ""
    case GuessResult.GameFinished(gameResultShow) => gameResultShow.show
  }

  implicit def guessResultShowWithFB[G, FB](implicit
    guessResult: Show[GuessResult[G]],
    fbShow: Show[FB]
  ): Show[GuessResultWithFeedback[GuessResult[G], FB]] =
    Show.show { result =>
      val feedback = fbShow.show(result.feedback)
      if (feedback == "") result.guessResult.show
      else feedback
    }

  implicit val extendedGuessResultShow: Show[NumberGameFeedback] =
    Show.show { guessFeedback =>
      s"Your number is ${guessFeedback.toString.toLowerCase} than the guessed number. Try again!"
    }
}