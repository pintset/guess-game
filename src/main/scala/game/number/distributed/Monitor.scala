package game.number.distributed

import cats.effect.{Async, Resource}
import cats.effect.kernel.{Ref, Sync}
import cats.implicits.toFunctorOps

trait Monitor[F[_], R] {
  def tryEnter(resource: R): Resource[F, Boolean]
}

object Monitor {
  def make[F[_]: Async, R]: F[Monitor[F, R]] =
    Ref.of[F, Set[R]](Set.empty).map { activeGamesRef =>
      new Monitor[F, R] {
        def tryEnter(resource: R): Resource[F, Boolean] =
          Resource.make {
            activeGamesRef.modify { set =>
              if (set.contains(resource)) (set, false)
              else (set + resource, true)
            }
          } { acquired =>
            Sync[F].whenA(acquired) {
              activeGamesRef.update(_ - resource)
            }
          }
      }
    }
}