package engine.core

import cats.Monad
import cats.effect.kernel.Ref
import cats.implicits.toFunctorOps
import cats.mtl.Stateful

object StatefulRef {
  def of[F[_]: Ref.Make: Monad, A](initialState: A): F[Stateful[F, A]] = Ref.of[F, A](initialState).map { ref =>
    new Stateful[F, A] {
      def monad: Monad[F] = implicitly
      def get: F[A] = ref.get
      def set(s: A): F[Unit] = ref.set(s)
    }
  }
}