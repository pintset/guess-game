package engine.feedback

import cats.Show
import cats.implicits.toShow
import engine.service.core.GameStatus

object domain {
  case class GuessResultWithFeedback[GuessResult, Feedback](guessResult: GuessResult, feedback: Feedback)

  object GuessResultWithFeedback {

    implicit def guessResultShow[GuessResult, Feedback](
        implicit gameStatus: GameStatus[GuessResult],
        guessResultShow: Show[GuessResult],
        feedbackShow: Show[Feedback]
        ): Show[GuessResultWithFeedback[GuessResult, Feedback]] = Show.show { guessResultWithFeedback =>
      if (gameStatus.gameIsFinished(guessResultWithFeedback.guessResult))
        guessResultWithFeedback.guessResult.show
      else
        guessResultWithFeedback.feedback.show
    }
  }
}