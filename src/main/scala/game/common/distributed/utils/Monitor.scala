package game.common.distributed.utils

import cats.Monad
import cats.effect.kernel.Ref
import cats.effect.Resource
import cats.implicits.{catsSyntaxApplicativeByName, toFunctorOps}

trait Monitor[F[_], R] {
  def tryEnter(resource: R): Resource[F, Boolean]
}

object Monitor {
  def make[F[_]: Monad: Ref.Make, R]: F[Monitor[F, R]] =
    Ref.of[F, Set[R]](Set.empty).map { setRef =>
      new Monitor[F, R] {
        def tryEnter(resource: R): Resource[F, Boolean] =
          Resource.make {
            setRef.modify { set =>
              if (set.contains(resource)) (set, false)
              else (set + resource, true)
            }
          } { acquired =>
            setRef.update(_ - resource).whenA(acquired)
          }
      }
    }
}