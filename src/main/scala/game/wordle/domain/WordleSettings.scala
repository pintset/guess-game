package game.wordle.domain

import fs2.io.file.Path

// TODO File paths
// val guessWordsPath: Path = Path("guess_words.txt")
// val validWordsPath: Path = Path("valid_words.txt")
// TODO Проблема в том, что в качестве DTO на сервер пути приходить не могут никак. Временное решение
case class WordleSettings private(
  language: String,
  maxNumberOfAttempts: Int = 5
)