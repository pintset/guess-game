package game.wordle.domain

case class ValidationParams(
  wordLength: Int,
  alphabet: Set[Char],
  allowedWords: Set[String]
)