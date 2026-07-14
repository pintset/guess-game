package engine.service.core

import cats.effect.Concurrent
import cats.effect.implicits.genConcurrentOps_
import cats.implicits.{catsSyntaxFlatten, toFunctorOps}

trait SecretProvider[F[_], G] {
  def getSecret: F[G]
}

object SecretProvider {
  def make[F[_]: Concurrent, G](secretGenerator: GameSecretGenerator[F, G]): F[SecretProvider[F, G]] =
    secretGenerator
      .generateSecret
      .memoize
      .map { secret =>
        new SecretProvider[F, G] {
          def getSecret: F[G] = secret
        }
      }
}