package game.number.standalone.app.config

import cats.Show
import cats.implicits.toShow
import engine.core.domain
import game.number.standalone.model.domain.GuessNumberGameFeedback
import engine.core.domain.GuessResult
import engine.feedback.domain.GuessResultWithFeedback

// TODO В самой игре (Number) тоже тоже можно выделить общую часть, которая используется и standalone и distributed частями
object GameShowInstances {
  // В целом, это, наверное, всё Game Specific. Т.е. это относиться к Number Guess Game

  implicit def optionShow[A](implicit s: Show[A]): Show[Option[A]] = Show.show {
    case None => ""
    case Some(a) => s.show(a)
  }

  implicit def guessResultShow[A: Show]: Show[GuessResult[A]] = Show.show {
    case GuessResult.AttemptsAvailable => ""
    case GuessResult.GameFinished(gameResultShow) => gameResultShow.show
  }

  implicit def guessResultShowWithFB[G, FB](implicit guessResult: Show[domain.GuessResult[G]], fbShow: Show[FB]): Show[GuessResultWithFeedback[domain.GuessResult[G], FB]] = Show.show { result =>
    val feedback = fbShow.show(result.feedback)
    if (feedback == "") result.guessResult.show
    else feedback
  }

  //////////////// Потенциально логику выше нужно описать иначе где-то. Подумать.

  implicit val extendedGuessResultShow: Show[GuessNumberGameFeedback] = Show.show { guessFeedback =>
    s"Your number is ${guessFeedback.toString.toLowerCase} than the guessed number. Try again!"
  }
}