package game.number.standalone.service

import cats.effect._
import game.number.standalone.model.domain.{Guess, GuessNumberGameSettings}
import engine.service.core.GameSecretGenerator

import scala.util.Random

object NumberGameSecretGenerator {
  def make[F[_]: Sync]: GameSecretGenerator[F, GuessNumberGameSettings, Guess] =
    settings => Sync[F].delay(Guess.unsafeOf(Random.between(settings.minNumber.value, settings.maxNumber.value + 1)))
}