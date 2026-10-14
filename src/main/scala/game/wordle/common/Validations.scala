package game.wordle.common

object Validations {
  def hasLength(expectedLength: Int, s: String): Either[String, String] = {
    val length = s.length
    Either.cond(
      length == expectedLength,
      s,
      s"Provided word contains $length letters instead of $expectedLength"
    )
  }

  def hasValidLetters(letters: Set[Char], s: String): Either[String, String] = {
    val invalidLetters = s.filterNot(s => letters.contains(s.toLower))
    Either.cond(
      invalidLetters.isEmpty,
      s,
      s"Provided word contains symbol(s) which are not allowed: ${invalidLetters.distinct.mkString(", ")}."
    )
  }

  def isSupportedWord(supportedWords: Set[String], s: String): Either[String, String] =
    Either.cond(
      supportedWords.contains(s),
      s,
      s"This word is not supported: $s"
    )

  def isSupportedLanguage(supportedLanguages: Set[String], language: String): Either[String, String] =
    Either.cond(
      supportedLanguages.contains(language),
      language,
      s"""The language "$language" is not supported."""
    )
}