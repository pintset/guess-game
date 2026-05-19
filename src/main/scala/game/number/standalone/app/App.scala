package game.number.standalone.app

import Configuration.{Feedback, GResult, MyComposedF, MyF, numberGuessGameApp, numberGuessGameWithFeedbackApp}
import engine.core.{GuessGameApp, domain}
import engine.feedback.domain.GuessResultWithFeedback

object App {
//  def run(): MyF[Int, numberGuessGameWithFeedbackApp.GuessResult] =
//    Configuration.numberGuessGameWithFeedbackApp.run

//  def run(): MyF[Int, numberGuessGameApp.GuessResult] =
//    Configuration.numberGuessGameApp.run

  def run() =
    NewConfiguration.numberGuessGameWithFeedbackApp.run
}