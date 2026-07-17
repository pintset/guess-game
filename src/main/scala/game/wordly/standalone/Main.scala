package game.wordly.standalone

import cats.effect
import cats.effect.{ExitCode, IOApp}
import game.wordly.standalone.app.App

object Main extends IOApp {
  def run(args: List[String]): effect.IO[ExitCode] =
    App.run()
      .as(ExitCode.Success)
}