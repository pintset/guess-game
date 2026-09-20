package engine.feedback

import engine.core.service.GameStatus
import engine.core.syntax._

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