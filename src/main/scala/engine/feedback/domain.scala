package engine.feedback

import engine.core.domain.GuessResult.GuessResultOps
import engine.core.services.GameStatus

object domain {
  case class GuessResultWithFeedback[R, FB](
    guessResult: R,
    feedback: FB
  )

  object GuessResultWithFeedback {
    implicit def gameStatus[R: GameStatus, FB]: GameStatus[GuessResultWithFeedback[R, FB]] =
      _.guessResult.gameIsFinished
  }
}