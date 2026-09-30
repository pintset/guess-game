package game.wordle.standalone.services

import cats.Monad
import cats.effect.{Async, Sync}
import cats.implicits.{catsSyntaxApplicativeId, catsSyntaxTuple2Semigroupal}
import fs2.io.file.{Files, Path}

trait Words[F[_]] {
  def allWords: F[List[String]]
  def isValidWord(word: String): F[Boolean]
}

// Valid words are required for validation of entered words. So there is no way to cheat
// and provide just letters which will allow to figure out the right answer

object Words {
  // val guessWordsPath: Path = Path("guess_words.txt")
  // val validWordsPath: Path = Path("valid_words.txt")

  def make[F[_]: Sync: Files](guessWordsPath: Path, validWordsPath: Path): F[Words[F]] = {
    def loadWords(filePath: Path): F[List[String]] =
      Files[F].readUtf8Lines(filePath).compile.toList

    (loadWords(guessWordsPath), loadWords(validWordsPath)).mapN { (guessWords, validWords) =>
      new Words[F] {
        def allWords: F[List[String]] = guessWords.pure[F]
        def isValidWord(word: String): F[Boolean] = validWords.contains(word).pure[F]
      }
    }
  }
}