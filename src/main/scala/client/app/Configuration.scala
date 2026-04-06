package client.app

import cats.data.ReaderT
import client.app.config.{GameShowInstances, LiveGameShowInstances}
import client.service.{GameService, LiveGameService}
import client.service.GameService.GameServiceOp

object Configuration {
  type Environment = GameService with GameShowInstances

  type MyComposedF[A] = GameServiceOp[A]

  type AppOp[A] = ReaderT[MyComposedF, Environment, A]

  val liveEnv = new LiveGameService with LiveGameShowInstances

  def readEnv: AppOp[Environment] = ReaderT.ask
}
