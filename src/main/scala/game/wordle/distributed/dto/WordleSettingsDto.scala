package game.wordle.distributed.dto

case class WordleSettingsDto(
  language: String,
  maxNumberOfAttempts: Int
)