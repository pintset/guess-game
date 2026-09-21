package game.number.services

import cats.Functor
import cats.effect.std.Random
import cats.implicits.toFunctorOps
import engine.core.services.GameSecretGenerator
import game.number.domain.{Guess, GuessNumberGameSettings}

object NumberGameSecretGenerator {
  def make[F[_]: Random: Functor]: GameSecretGenerator[F, GuessNumberGameSettings, Guess] =
    settings => Random[F].betweenInt(settings.minNumber.value, settings.maxNumber.value + 1).map(Guess.unsafeOf)
}