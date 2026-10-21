package game.wordle.services

import cats.effect.Sync
import cats.effect.std.Random
import cats.implicits.{toFlatMapOps, toFunctorOps}
import engine.core.services.GameSecretGenerator
import fs2.io.file.Files
import game.wordle.domain.{Guess, WordleSettings}

object WordleSecretGenerator {
  def make[F[_]: Sync: Files: Random]: GameSecretGenerator[F, WordleSettings, Guess] =
    settings =>
      WordBank
        .load(settings.language)
        .flatMap { words =>
          Random[F].betweenInt(0, words.guessWords.length).map(words.guessWords).map(Guess.unsafeOf)
        }
}