package engine.feedback

import cats.Show
import cats.implicits.toShow
import engine.service.core.GameStatus
import engine.core.syntax._

object domain {
  case class GuessResultWithFeedback[GuessResult, Feedback](guessResult: GuessResult, feedback: Option[Feedback])

  object GuessResultWithFeedback {

    implicit def guessResultShow[GuessResult, Feedback](
        implicit gameStatus: GameStatus[GuessResult],
        guessResultShow: Show[GuessResult],
        feedbackShow: Show[Feedback]
        ): Show[GuessResultWithFeedback[GuessResult, Feedback]] = Show.show { guessResultWithFeedback =>
      if (guessResultWithFeedback.guessResult.gameIsFinished)
        guessResultWithFeedback.guessResult.show
      else
        guessResultWithFeedback.feedback.show
    }
  }
}