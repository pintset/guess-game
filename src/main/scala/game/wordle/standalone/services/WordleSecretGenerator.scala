package game.wordle.standalone.services

import cats.FlatMap
import cats.effect.Sync
import cats.effect.std.Random
import cats.implicits.{catsSyntaxFlatMapOps, toFlatMapOps, toFunctorOps}
import engine.core.services.GameSecretGenerator
import fs2.io.file.Files
import game.wordle.domain.WordleSettings

//object WordleSecretGenerator {
//  // TODO Get files using settings
//  def make[F[_]: Random: FlatMap](words: Words[F]): GameSecretGenerator[F, WordleSettings, String] =
//    settings =>
//      words.allWords >>= { words => Random[F].betweenInt(0, words.length).map(words)
//  }
//}

object WordleSecretGenerator {
  // TODO Get files using settings
  def make[F[_]: Sync: Files: Random]: GameSecretGenerator[F, WordleSettings, String] =
    settings =>
      Words
        .make(settings.guessWordsPath, settings.validWordsPath)
        .flatMap { words =>
          words.allWords >>= { words => Random[F].betweenInt(0, words.length).map(words) }
        }
}