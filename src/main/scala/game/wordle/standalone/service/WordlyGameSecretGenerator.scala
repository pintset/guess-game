package game.wordle.standalone.service

import cats.effect.Sync
import cats.implicits.{catsSyntaxFlatMapOps, toFunctorOps}
import engine.service.core.GameSecretGenerator

object WordlyGameSecretGenerator {
  // TODO Accept F[Words[F]] ???
  def make[F[_]: Sync](words: Words[F]): GameSecretGenerator[F, String] = new GameSecretGenerator[F, String] {
    def generateSecret: F[String] =
      words.allWords >>= { words =>
        // settings => Random[F].betweenInt(settings.minNumber.value, settings.maxNumber.value + 1).map(Guess.unsafeOf)
        Sync[F].delay(Random.between(0, words.length)).map(words)
      }
  }
}