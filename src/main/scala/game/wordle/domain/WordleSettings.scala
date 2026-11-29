package game.wordle.domain

import game.wordle.common.Validations

case class WordleSettings private(
  language: String,
  maxNumberOfAttempts: Int
)

object WordleSettings {
  val MaxNumberOfAttempts = 5

  def make[F[_]](
    supportedLanguages: Set[String],
    language: String,
    maxNumberOfAttempts: Int = MaxNumberOfAttempts
  ): Either[String, WordleSettings] =
    Validations.isSupportedLanguage(supportedLanguages, language).map { language =>
      WordleSettings.unsafe(language, maxNumberOfAttempts)
    }

  def unsafe(language: String, maxNumberOfAttempts: Int = MaxNumberOfAttempts): WordleSettings =
    WordleSettings(
      language,
      maxNumberOfAttempts
    )
}