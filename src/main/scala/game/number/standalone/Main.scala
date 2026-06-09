package game.number.standalone

import cats.effect
import cats.effect.{ExitCode, IOApp}
import engine.service.core.GamePlay.GamePlayState
import game.number.standalone.app.App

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
      .run(GamePlayState.initial)
      .as(ExitCode.Success)
}