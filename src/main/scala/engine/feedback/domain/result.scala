package engine.feedback.domain

import engine.core.domain.GameStatus
import engine.core.domain.result.GuessResult.GuessResultOps

object result {
  case class GuessResultWithFeedback[R, FB](
    guessResult: R,
    feedback: FB
  )

  object GuessResultWithFeedback {
    implicit def gameStatus[R: GameStatus, FB]: GameStatus[GuessResultWithFeedback[R, FB]] =
      _.guessResult.gameIsFinished
  }
}