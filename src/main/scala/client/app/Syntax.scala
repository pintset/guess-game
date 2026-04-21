package client.app

import cats._
import cats.implicits._
import cats.effect._
import cats.effect.implicits._
import cats.data.{ReaderT, StateT}
import client.app.Configuration.{AppOp, MyComposedF}
import client.service.GameService
import client.service.GameService.GameServiceOp
// import client.service.GameSettingsProvider.GameSettingsOp

object Syntax {
//  // TODO Denis Define FunctionK
//  implicit class GameServiceOps[A](gsOp: GameServiceOp[A]) {
//    def toAppOp: AppOp[A] = {
//      val appStateT =
//        for {
//          appState <- StateT.get[IO, AppState]
//          stateValTuple <- StateT.liftF(gsOp.run(appState.gamesState))
//          (gamesState, someAVal) = stateValTuple
//          _ <- StateT.modify[IO, AppState](appState => appState.copy(gamesState = gamesState))
//        } yield someAVal
//
//      ReaderT.liftF(appStateT)
//    }
//  }
//
//  implicit class GameSettingsOps[A](gsOp: GameSettingsOp[A]) {
//    def toAppOp: AppOp[A] = {
//      val appStateT =
//        for {
//          appState <- StateT.get[IO, AppState]
//          stateValTuple <- StateT.liftF(gsOp.run(appState.gamesSettingsState))
//          (newGamesSettingsState, someAVal) = stateValTuple
//          _ <- StateT.modify[IO, AppState](appState => appState.copy(gamesSettingsState = newGamesSettingsState))
//        } yield someAVal
//
//      ReaderT.liftF(appStateT)
//    }
//  }

//  implicit class GameServiceOps[A](gsOp: GameServiceOp[A]) {
//    def toAppOp: AppOp[A] =
//      ReaderT.liftF(gsOp)
//  }
//
//  implicit class IOOps[A](io: IO[A]) {
//    def toAppOp: AppOp[A] = {
//      val gameServiceOpLevel: GameServiceOp[A] = StateT.liftF(io)
//      gameServiceOpLevel.toAppOp
//    }
//  }
}