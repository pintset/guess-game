package game.wordle.services

import cats.ApplicativeThrow
import cats.effect.Sync
import cats.effect.implicits.genConcurrentOps_
import cats.effect.kernel.Concurrent
import cats.implicits.{catsSyntaxApplicativeId, catsSyntaxTuple2Semigroupal, toFlatMapOps, toFunctorFilterOps}
import fs2.io.file.{Files, Path, WalkOptions}
import cats.implicits._
import cats.effect.syntax._

import java.nio.file.FileSystems
import scala.util.control.NoStackTrace

case class Words(
  guessWords: List[String],
  validWords: List[String], // Allow more words to enter, but exclude them from guess words
  alphabet: Set[Char],
  length: Int,
  language: String
)

// Valid words are required for validation of entered words. So there is no way to cheat
// and provide just letters which will allow to figure out the right answer

object Words {
  case class WordsFileNotFound(file: String, language: String) extends NoStackTrace

  val filesPath = Path(".")
  val guessWordsFileNameTemplate = "_guess_words.txt"
  val validWordsFileNameTemplate = "_valid_words.txt"

  def getSupportedLanguages[F[_]: Sync: Files](dir: Path): F[Set[String]] = {
    val matcher = FileSystems.getDefault.getPathMatcher(s"glob:??$guessWordsFileNameTemplate")

    Files[F]
      .walk(dir, WalkOptions.Default.withMaxDepth(1))
      .mapFilter { path =>
        val fileName = path.fileName.toNioPath
        if (matcher.matches(fileName)) Some(fileName.toString.substring(0, 2))
        else None
      }
      .compile
      .to(Set)
  }

  def load[F[_]: Sync: Files](lang: String): F[Words] = {
    // TODO Предусмотреть ситуацию, когда языки не доступны вообще

    def loadWords(filePath: Path): F[List[String]] =
      Files[F].readUtf8Lines(filePath).compile.toList

    val guessWordsPath = Path(lang + guessWordsFileNameTemplate)
    val validWordsPath = Path(lang + validWordsFileNameTemplate)

    for {
      guessWords <-
        Files[F].exists(guessWordsPath)
          .flatMap(exists => ApplicativeThrow[F].raiseUnless(exists)(WordsFileNotFound(guessWordsPath.toString, lang)))
          .flatMap(_ => loadWords(guessWordsPath))
      validWords <-
        Files[F].exists(validWordsPath)
          .flatMap(exists => if (exists) loadWords(validWordsPath) else guessWords.pure[F])
    } yield Words(
      guessWords,
      validWords,
      validWords.foldLeft(Set.empty[Char])(_ ++ _),
      guessWords.head.length,
      lang
    )

//    (loadWords(guessWordsPath), loadWords(validWordsPath)).mapN { (guessWords, validWords) =>
//      new Words[F] {
//        def allWords: F[List[String]] = guessWords.pure[F]
//        def isValidWord(word: String): F[Boolean] = validWords.contains(word).pure[F]
//      }
//    }
  }
}