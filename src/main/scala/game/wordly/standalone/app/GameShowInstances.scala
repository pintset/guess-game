package game.wordly.standalone.app

import cats.Show
import cats.implicits.toShow
import engine.core.domain.GuessResult
import engine.core.syntax.GuessResultOps
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core.GameStatus

object GameShowInstances {
  implicit def guessResultShowWithFB[G, FB](implicit guessResult: Show[GuessResult[G]], fbShow: Show[FB], gameStatus: GameStatus[GuessResult[G]]): Show[GuessResultWithFeedback[GuessResult[G], FB]] = Show.show { result =>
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
