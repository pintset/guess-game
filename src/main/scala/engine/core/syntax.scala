package engine.core

import cats._
import cats.implicits._
import cats.mtl.{Ask, Stateful, Tell}
import engine.service.core.GameStatus

object syntax {
//  // TODO Denis Define FunctionK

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

  implicit class GuessResultOps[GuessResult](private val guessResult: GuessResult) extends AnyVal {
    def gameIsFinished(implicit gameStatus: GameStatus[GuessResult]): Boolean =
      gameStatus.gameIsFinished(guessResult)
  }
}