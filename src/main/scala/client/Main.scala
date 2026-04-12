package client

import cats.effect
import cats.effect.{ExitCode, IOApp}
import client.app.{App, AppState, Configuration}
import client.service.GameService.GamesState

object Main extends IOApp {
  override def run(args: List[String]): effect.IO[ExitCode] =
    App.run()
      .run(Configuration.liveEnv)
      .run(AppState.empty)
      .as(ExitCode.Success)
}