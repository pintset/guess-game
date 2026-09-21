package game.common.distributed.utils

import cats.effect.kernel.{Ref, Sync}
import cats.effect.{Async, Resource}
import cats.implicits.toFunctorOps

trait Monitor[F[_], R] {
  def tryEnter(resource: R): Resource[F, Boolean]
}

object Monitor {
  def make[F[_]: Async, R]: F[Monitor[F, R]] =
    Ref.of[F, Set[R]](Set.empty).map { setRef =>
      new Monitor[F, R] {
        def tryEnter(resource: R): Resource[F, Boolean] =
          Resource.make {
            setRef.modify { set =>
              if (set.contains(resource)) (set, false)
              else (set + resource, true)
            }
          } { acquired =>
            Sync[F].whenA(acquired) {
              setRef.update(_ - resource)
            }
          }
      }
    }
}