package game.wordle.services

import cats.effect.Sync
import fs2.io.file.Files

trait SupportedLanguages[F[_]] {
  def getSupportedLanguages: F[Set[String]]
}

object SupportedLanguages {
  def make[F[_]: Sync: Files]: SupportedLanguages[F] =
    new SupportedLanguages[F] {
      def getSupportedLanguages: F[Set[String]] =
        WordBank.getSupportedLanguages(WordBank.filesPath)
    }
}