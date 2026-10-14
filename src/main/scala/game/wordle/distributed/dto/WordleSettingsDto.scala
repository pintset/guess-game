package game.wordle.distributed.dto

import game.wordle.domain.WordleSettings

case class WordleSettingsDto private(
  language: String,
  maxNumberOfAttempts: Int
)

object WordleSettingsDto {
  def fromDomain(settings: WordleSettings): WordleSettingsDto =
    WordleSettingsDto(
      settings.language,
      settings.maxNumberOfAttempts
    )
}