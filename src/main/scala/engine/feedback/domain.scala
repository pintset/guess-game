package engine.feedback

import cats.Show
import cats.implicits.toShow
import engine.core.domain.GuessResult
import engine.core.syntax._
import engine.service.core.GameStatus

object domain {
  case class GuessResultWithFeedback[GuessResult, Feedback](
    guessResult: GuessResult,
    feedback: Feedback
  )

  object GuessResultWithFeedback {
//    implicit def guessResultShow[GuessResult, Feedback](
//        implicit gameStatus: GameStatus[GuessResult],
//        guessResultShow: Show[GuessResult],
//        feedbackShow: Show[Feedback]
//        ): Show[GuessResultWithFeedback[GuessResult, Feedback]] = Show.show { guessResultWithFeedback =>
//      if (guessResultWithFeedback.guessResult.gameIsFinished)
//        guessResultWithFeedback.guessResult.show
//      else
//        guessResultWithFeedback.feedback.show
//    }

    // Куда нибудь это переметить? Тут проблема в том что используется конкретный тип GuessResult внутри
    // Т.е. оно принадлежит скорее GuessResult
//    implicit def gameStatusDomain[G, FB]: GameStatus[GuessResultWithFeedback[GuessResult[G], FB]] =
//      _.guessResult.gameIsFinished

    implicit def gameStatus[R: GameStatus, FB]: GameStatus[GuessResultWithFeedback[R, FB]] =
      _.guessResult.gameIsFinished
  }
}