package game.number.standalone.app

import engine.core.{GuessGameApp, domain}
import engine.feedback.domain.GuessResultWithFeedback
import game.number.standalone.app
import game.number.standalone.app.Configuration.{MyF, numberGuessGameWithFeedbackApp}

object App {
//  def run() =
//    Configuration.numberGuessGameWithFeedbackApp.run
  def run() =
    Configuration.numberGuessGameWithFeedbackApp.run

//  def run(): MyF[Int, numberGuessGameApp.GuessResult] =
//    Configuration.numberGuessGameApp.run

//  def run() =
//    NewConfiguration.numberGuessGameWithFeedbackApp.run
}