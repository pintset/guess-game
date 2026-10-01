package game.wordle.distributed.dto

case class WordleSettingsDto private(
  language: String,
  maxNumberOfAttempts: Int
)