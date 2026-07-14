package game.number.standalone.service

import cats.effect._
import cats.implicits.toFlatMapOps
import game.number.standalone.model.domain.GuessNumberGameSettings
import engine.service.core.{GameSecretGenerator, GameSettings}

import scala.util.Random

//object NumberGameSecretGenerator {
//  def make[F[_]: Sync]: GameSecretGenerator[F, GuessNumberGameSettings, Int] = new GameSecretGenerator[F, GuessNumberGameSettings, Int] {
//    override def generateSecret(settings: GuessNumberGameSettings): F[Int] =
//      Sync[F].delay(Random.between(settings.minNumber, settings.maxNumber + 1))
//  }
//}

object NumberGameSecretGenerator {
  def make[F[_]: Sync](guessNumberGameSettings: GameSettings[F, GuessNumberGameSettings]): GameSecretGenerator[F, Int] = new GameSecretGenerator[F, Int] {
    def generateSecret: F[Int] = {
      guessNumberGameSettings
        .getSettings
        .flatMap { settings =>
          Sync[F].delay(Random.between(settings.minNumber, settings.maxNumber + 1))
        }
    }
  }
}