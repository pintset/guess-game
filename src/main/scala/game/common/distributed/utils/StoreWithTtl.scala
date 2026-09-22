package game.common.distributed.utils

import cats.effect.implicits.genSpawnOps
import cats.effect.Clock
import cats.effect.{Async, Resource, Sync, Temporal}
// import cats.implicits.{catsSyntaxApplicativeId, catsSyntaxApplyOps, catsSyntaxFlatMapOps, toFlatMapOps, toFunctorOps}

import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import scala.concurrent.duration.{DurationInt, FiniteDuration}

import cats.syntax.all._
import cats.effect.syntax.all._

final case class Timed[V](
  value: V,
  lastAccessedAt: Instant
)

sealed trait AddResult
object AddResult {
  case object Added extends AddResult
  case object DuplicateId extends AddResult
  case object NoCapacity extends AddResult
}

final class StoreWithTtl[F[_]: Sync, K, V] private (
  chm: ConcurrentHashMap[K, Timed[V]],
  maxSoftCapacity: Int
) {
  def findAndTouch(key: K): F[Option[V]] =
    Clock[F].realTimeInstant.flatMap { now =>
      Sync[F].delay {
        Option(chm.computeIfPresent(key, (_, timed) => timed.copy(lastAccessedAt = now))).map(_.value)
      }
    }

  def add(key: K, value: V): F[AddResult] =
    Sync[F].delay(chm.size()).flatMap { size =>
      if (size >= maxSoftCapacity) AddResult.NoCapacity.pure[F].widen
      else
        Clock[F].realTimeInstant.flatMap { now =>
          Sync[F].delay {
            val existing = chm.putIfAbsent(key, Timed(value, now))
            if (existing == null) AddResult.Added
            else AddResult.DuplicateId
          }
        }
    }

  def remove(key: K): F[Unit] =
    Sync[F].delay(chm.remove(key)).void
}

object StoreWithTtl {
  def make[F[_]: Async, K, V](
    maxSoftCapacity: Int = 1_000_000,
    ttl: FiniteDuration = 5.minutes,
    cleanupInterval: FiniteDuration = 1.minute
  ): Resource[F, StoreWithTtl[F, K, V]] = {
    def removeExpired(chm: ConcurrentHashMap[K, Timed[V]]): F[Unit] =
      Temporal[F].realTimeInstant.flatMap { now => // Clock[F].realTimeInstant
        Sync[F].delay {
          val threshold = now.minusMillis(ttl.toMillis)
          chm.entrySet().removeIf(entry => entry.getValue.lastAccessedAt.isBefore(threshold))
        }.void
      }

    def cleanupLoop(chm: ConcurrentHashMap[K, Timed[V]]): F[Unit] =
      (Temporal[F].sleep(cleanupInterval) *> removeExpired(chm)).foreverM

    // 1.35 expected to help from growing of hash map
    Resource.eval(Sync[F].delay(new ConcurrentHashMap[K, Timed[V]]((maxSoftCapacity * 1.35).toInt)))
      .flatTap(chm => cleanupLoop(chm).background)
      .map(chm => new StoreWithTtl(chm, maxSoftCapacity))
  }
}
