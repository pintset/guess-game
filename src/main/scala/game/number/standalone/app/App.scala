package game.number.standalone.app

import Configuration.{Feedback, GResult, Guess, MyComposedF, gameStatus}
import engine.core.GameEngine
import engine.feedback.domain.GuessResultWithFeedback

object App {
  def run(): MyComposedF[GuessResultWithFeedback[GResult, Feedback]] = {
    GameEngine.program[MyComposedF, Guess, GuessResultWithFeedback[GResult, Feedback]]
  }
}