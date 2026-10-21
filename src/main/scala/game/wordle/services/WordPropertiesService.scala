package game.wordle.services

import cats.effect.Sync
import cats.implicits.toFunctorOps
import fs2.io.file.Files
import game.wordle.domain.WordProperties

trait WordPropertiesService[F[_]] {
  def getWordProperties(language: String): F[WordProperties]
}

object WordPropertiesService {
  def make[F[_]: Sync: Files]: WordPropertiesService[F] = new WordPropertiesService[F] {
    def getWordProperties(language: String): F[WordProperties] =
      WordBank.load(language)
        .map { words =>
          WordProperties(
            words.length,
            words.alphabet,
            words.validWords.toSet
          )
        }
  }
}