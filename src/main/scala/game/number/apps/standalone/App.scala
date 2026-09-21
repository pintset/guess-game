package game.number.apps.standalone

import cats.effect.IO
import game.number.GuessNumberGame

object App {
  //  def run() =
  //    Configuration.numberGuessGameWithFeedbackApp.run
  def run() =
    // GuessNumberGame.Console.app[IO].run
    GuessNumberGame.Console.distributedApp[IO].use_

  //  def run(): MyF[Int, numberGuessGameApp.GuessResult] =
  //    Configuration.numberGuessGameApp.run

  //  def run() =
  //    NewConfiguration.numberGuessGameWithFeedbackApp.run
}