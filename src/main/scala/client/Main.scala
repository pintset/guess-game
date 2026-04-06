package client

import cats.effect
import cats.effect.{ExitCode, IOApp}
import client.app.{App, Configuration}
import client.service.GameService.GamesState

//object Main extends IOApp {
//  override def run(args: List[String]): effect.IO[ExitCode] =
//    App.run()
//      .run(Configuration.liveEnv)
//      .run(GamesState.empty)
//      .as(ExitCode.Success)
//}

//object Main extends App {
//  import cats.effect.unsafe.implicits.global
//
//  App.run()
//    .run(Configuration.liveEnv)
//    .runA(GamesState.empty)
//    .unsafeRunSync()
//}

object Main {
  def main(args: Array[String]): Unit = {
    import cats.effect.unsafe.implicits.global

    App.run()
      .run(Configuration.liveEnv)
      .runA(GamesState.empty)
      .unsafeRunSync()
  }
}