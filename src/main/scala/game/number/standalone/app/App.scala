package game.number.standalone.app

import Configuration.{Feedback, GResult, MyComposedF}
import engine.core.GuessGameApp
import engine.feedback.domain.GuessResultWithFeedback

object App {
  def run(): MyComposedF[GuessResultWithFeedback[GResult, Feedback]] =
    Configuration.numberGuessGameApp.run
}