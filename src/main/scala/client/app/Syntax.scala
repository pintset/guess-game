package client.app

import cats._
import cats.implicits._
import cats.effect._
import cats.effect.implicits._
import cats.data.{ReaderT, StateT}
import cats.mtl.{Ask, Stateful, Tell}
import cats.mtl.syntax._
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

  implicit class AskOps[F[_]: Applicative, A](askA: Ask[F, A]) {
    def zoom[B](f: A => B): Ask[F, B] = new Ask[F, B] {
      override def applicative: Applicative[F] = implicitly
      override def ask[E2 >: B]: F[E2] = askA.ask.map(f)
    }
  }

  implicit class StatefulOps[F[_]: Monad, A](statefulA: Stateful[F, A]) {
    def zoom[B](f: A => B)(g: (A, B) => A): Stateful[F, B] = new Stateful[F, B] {
      override def monad: Monad[F] = implicitly
      override def get: F[B] = statefulA.get.map(f)
      override def set(b: B): F[Unit] = statefulA.modify(a => g(a, b))
    }

    def toAsk: Ask[F, A] = new Ask[F, A] {
      override def applicative: Applicative[F] = implicitly
      override def ask[E2 >: A]: F[E2] = statefulA.get.widen
    }

    def toTell: Tell[F, A] = new Tell[F, A] {
      override def functor: Functor[F] = implicitly
      override def tell(l: A): F[Unit] = statefulA.set(l)
    }
  }
}