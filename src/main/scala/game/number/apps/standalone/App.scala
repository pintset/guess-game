package game.number.apps.standalone

import cats.effect.IO
import engine.core.effects.Terminal
import game.common.distributed.client.HttpGuessGameApp.HttpGuessGameAppOps
import game.number.GuessNumberGame

object App {
  implicit val terminal: Terminal[IO] = Terminal.console[IO]

  //  def run() =
  //    Configuration.numberGuessGameWithFeedbackApp.run
  def run() =
    // GuessNumberGame.Console.app[IO].flatMap(_.run)
    GuessNumberGame.Console.distributedApp[IO].use_

  //  def run(): MyF[Int, numberGuessGameApp.GuessResult] =
  //    Configuration.numberGuessGameApp.run

  //  def run() =
  //    NewConfiguration.numberGuessGameWithFeedbackApp.run
}