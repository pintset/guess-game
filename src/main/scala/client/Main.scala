package client

import cats.effect
import cats.effect.{ExitCode, IOApp}
import client.app.Configuration.AppState
import client.app.{App, Configuration}
import client.service.GameService.GamesState

object Main extends IOApp {
//  override def run(args: List[String]): effect.IO[ExitCode] =
//    App.run()
//      .run(Configuration.liveEnv)
//      // .run(AppState.empty)
//      .run(GamesState.empty)
//      .as(ExitCode.Success)

  override def run(args: List[String]): effect.IO[ExitCode] =
    App.run()
      .run(AppState.empty)
      .as(ExitCode.Success)
}