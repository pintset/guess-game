package engine.feedback

import engine.core.syntax._
import engine.service.core.GameStatus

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