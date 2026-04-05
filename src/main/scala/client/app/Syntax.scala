package client.app

import cats.data.{ReaderT, StateT}
import cats.effect._
import client.app.Configuration.AppOp
import client.service.GameService.GameServiceOp

object Syntax {

  implicit class IOOps[A](io: IO[A]) {
    def toAppOp: AppOp[A] = {
      val gameServiceOpLevel: GameServiceOp[A] = StateT.liftF(io)
      val appOpLevel = ReaderT.liftF(gameServiceOpLevel)
      appOpLevel
    }
  }

  implicit class GameServiceOps[A](gsOp: GameServiceOp[A]) {
    def toAppOp: AppOp[A] =
      ReaderT.liftF(gsOp)
  }
}
