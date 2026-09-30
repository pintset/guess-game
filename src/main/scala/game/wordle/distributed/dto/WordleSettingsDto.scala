package game.wordle.distributed.dto

case class WordleSettingsDto private(
  guessWordsPath: String,
  validWordsPath: String,
  maxNumberOfAttempts: Int
)