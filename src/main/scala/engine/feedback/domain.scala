package engine.feedback

import engine.core.domain.GuessResult

object domain {
  case class GuessResultWithFeedback[GuessResult, Feedback](guessResult: GuessResult, feedback: Feedback)
}