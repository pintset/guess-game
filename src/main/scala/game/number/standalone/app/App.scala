package game.number.standalone.app

import Configuration.{MyF, numberGuessGameApp, numberGuessGameWithFeedbackApp}
import engine.core.{GuessGameApp, domain}
import engine.feedback.domain.GuessResultWithFeedback
import game.number.standalone.app

object App {
  def run() =
    Configuration.numberGuessGameWithFeedbackApp.run

//  def run(): MyF[Int, numberGuessGameApp.GuessResult] =
//    Configuration.numberGuessGameApp.run

//  def run() =
//    NewConfiguration.numberGuessGameWithFeedbackApp.run
}