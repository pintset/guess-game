package game.wordle.standalone.model

object domain {
  // Is the position of letter is valid/correct?
  // Is the letter is used inside the word?
  object LetterPosition extends Enumeration {
    val Correct, Incorrect, Missing = Value
  }
}
