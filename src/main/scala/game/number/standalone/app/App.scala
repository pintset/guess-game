package game.number.standalone.app

import Configuration.{Feedback, GResult, MyComposedF}
import engine.core.{GuessGameApp, domain}
import engine.feedback.domain.GuessResultWithFeedback

object App {
  def run(): MyComposedF[GuessResultWithFeedback[GResult, Feedback]] =
    Configuration.numberGuessGameWithFeedbackApp.run

//  def run(): MyComposedF[domain.GuessResult[Int]] =
//    Configuration.numberGuessGameApp.run
}