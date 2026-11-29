package game.wordle.services

import cats.effect.Sync
import cats.implicits.{catsSyntaxApplicativeId, toFlatMapOps, toFunctorFilterOps}
import fs2.io.file.{Files, Path, WalkOptions}
import cats.implicits._

import java.nio.file.FileSystems
import scala.util.control.NoStackTrace

case class WordBank(
  guessWords: List[String],
  validWords: List[String], // Allow more words to enter, but exclude them from guess words
  alphabet: Set[Char],
  length: Int,
  language: String
)

// Valid words are required for validation of entered words. So there is no way to cheat
// and provide just letters which will allow to figure out the right answer

object WordBank {
  case class WordBankFileNotFound(file: String, language: String) extends NoStackTrace

  val FilesPath: Path = Path("./word_banks")
  private val guessWordsFileNameTemplate = "_guess_words.txt"
  private val validWordsFileNameTemplate = "_valid_words.txt"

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

  def load[F[_]: Sync: Files](lang: String): F[WordBank] = {
    def loadWords(filePath: Path): F[List[String]] =
      Files[F].readUtf8Lines(filePath).compile.toList

    val guessWordsPath = FilesPath / Path(lang + guessWordsFileNameTemplate)
    val validWordsPath = FilesPath / Path(lang + validWordsFileNameTemplate)

    for {
      guessWords <-
        Files[F]
          .exists(guessWordsPath)
          .ifM(
            ifTrue  = loadWords(guessWordsPath),
            ifFalse = WordBankFileNotFound(guessWordsPath.toString, lang).raiseError[F, List[String]]
          )
      validWords <-
        Files[F]
          .exists(validWordsPath)
          .ifM(
            ifTrue  = loadWords(validWordsPath),
            ifFalse = guessWords.pure[F]
          )
    } yield WordBank(
      guessWords,
      validWords,
      (guessWords ++ validWords).foldLeft(Set.empty[Char])(_ ++ _),
      guessWords.head.length,
      lang
    )
  }
}