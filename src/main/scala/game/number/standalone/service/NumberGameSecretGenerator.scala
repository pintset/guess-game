package game.number.standalone.service

import cats.Functor
import cats.effect.std.Random
import cats.implicits.toFunctorOps
import game.number.standalone.model.domain.{Guess, GuessNumberGameSettings}
import engine.service.core.GameSecretGenerator

object NumberGameSecretGenerator {
  def make[F[_]: Random: Functor]: GameSecretGenerator[F, GuessNumberGameSettings, Guess] =
    settings => Random[F].betweenInt(settings.minNumber.value, settings.maxNumber.value + 1).map(Guess.unsafeOf)
}