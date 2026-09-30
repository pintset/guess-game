package game.wordle.common

import cats.Show
import cats.implicits.toShow
import engine.core.domain.GameStatus
import engine.core.domain.result.GuessResult
import engine.feedback.domain.result.GuessResultWithFeedback

object GuessResultShowInstances {
  implicit def guessResultShowWithFB[G, FB](implicit
    guessResult: Show[GuessResult[G]],
    fbShow: Show[FB],
    gameStatus: GameStatus[GuessResult[G]]
  ): Show[GuessResultWithFeedback[GuessResult[G], FB]] =
    Show.show { result =>
      val feedback = fbShow.show(result.feedback)
      if (result.gameIsFinished)
        feedback + "\n" + result.guessResult.show
      else
        feedback
    }

  //////////////// Потенциально логику выше нужно описать иначе где-то. Подумать.

  implicit val extendedGuessResultShow: Show[List[String]] = Show.show { guessFeedback =>
    guessFeedback.mkString("\n")
  }
}