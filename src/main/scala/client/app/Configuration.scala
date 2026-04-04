package client.app

import cats.data.ReaderT
import client.service.{GameService, LiveGameService}
import client.service.GameService.GameServiceOp

object Configuration {
  type Environment = GameService

  type MyComposedF[A] = GameServiceOp[A]

  type AppOp[A] = ReaderT[MyComposedF, Environment, A]

  val liveEnv = new LiveGameService {}

  def readEnv: AppOp[Environment] = ReaderT.ask
}
