package game.wordle

import fs2.io.file.Path

object domain {
  // Is the position of letter is valid/correct?
  // Is the letter is used inside the word?
  object LetterPosition extends Enumeration {
    val Correct, Incorrect, Missing = Value
  }

  // TODO File paths
  // val guessWordsPath: Path = Path("guess_words.txt")
  // val validWordsPath: Path = Path("valid_words.txt")
  // TODO Проблема в том, что в качестве DTO на сервер пути приходить не могут никак. Временное решение
  case class WordleSettings private(
    guessWordsPath: Path,
    validWordsPath: Path,
    maxNumberOfAttempts: Int
  )
}