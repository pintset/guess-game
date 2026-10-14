package game.wordle.domain

import cats.data.ValidatedNec
import cats.effect.Concurrent
import cats.effect.implicits.genConcurrentOps_
import cats.implicits.{toFlatMapOps, toFunctorOps}
import fs2.io.file.Path
import game.number.domain.NumberGameSettings
import game.number.domain.NumberGameSettings.MinDistance
import game.wordle.common.Validations
import game.wordle.distributed.dto.WordleSettingsDto
import game.wordle.services.ValidationParamsService

// TODO File paths
// val guessWordsPath: Path = Path("guess_words.txt")
// val validWordsPath: Path = Path("valid_words.txt")
// TODO Проблема в том, что в качестве DTO на сервер пути приходить не могут никак. Временное решение
case class WordleSettings private(
  language: String,
  maxNumberOfAttempts: Int = 5
)

object WordleSettings {
  val MaxNumberOfAttempts = 5

  def unsafe(language: String, maxNumberOfAttempts: Int = MaxNumberOfAttempts): WordleSettings =
    WordleSettings(
      language,
      maxNumberOfAttempts
    )
}

trait Parser[F[_], I, O] {
  def parse(input: I): F[Either[String, O]]
}

object WordleSettingsParser {
  def make[F[_]: Concurrent](validationParamsService: ValidationParamsService[F]): F[Parser[F, WordleSettingsDto, WordleSettings]] =
    validationParamsService.getSupportedLanguages
      .memoize
      .map { supportedLanguagesF =>
        new Parser[F, WordleSettingsDto, WordleSettings] {
          def parse(input: WordleSettingsDto): F[Either[String, WordleSettings]] =
            supportedLanguagesF.map { supportedLanguages =>
              Validations.isSupportedLanguage(supportedLanguages, input.language).map { language =>
                WordleSettings(language, input.maxNumberOfAttempts)
              }
            }
        }
      }
}