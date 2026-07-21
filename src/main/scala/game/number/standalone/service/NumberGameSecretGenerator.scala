package game.number.standalone.service

import cats.effect._
import game.number.standalone.model.domain.GuessNumberGameSettings
import engine.service.core.GameSecretGenerator

import scala.util.Random

object NumberGameSecretGenerator {
  def make[F[_]: Sync]: GameSecretGenerator[F, GuessNumberGameSettings, Int] =
    settings => Sync[F].delay(Random.between(settings.minNumber, settings.maxNumber + 1))
}