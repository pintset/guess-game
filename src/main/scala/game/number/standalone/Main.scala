package game.number.standalone

import cats.effect
import cats.effect.{ExitCode, IOApp}
import game.number.standalone.app.App
import game.number.standalone.app.MixConfiguration.AppState

// import game.number.standalone.app.NewConfiguration.AppState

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