package game.number.standalone.app

import Configuration.{Feedback, GResult, MyComposedF, MyF, numberGuessGameApp}
import engine.core.{GuessGameApp, domain}
import engine.feedback.domain.GuessResultWithFeedback

object App {
  def run() =
    Configuration.numberGuessGameWithFeedbackApp.run

//  def run(): MyF[Int, numberGuessGameApp.GuessResult] =
//    Configuration.numberGuessGameApp.run
}