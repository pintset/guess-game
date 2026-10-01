package game.wordle.services

import engine.core.services.GamePlay.GamePlayState
import game.wordle.domain.{Guess, LetterPosition}

import scala.Console.{BLACK_B, BOLD, GREEN_B, RESET, YELLOW_B}

object WordleGuessAnalyzer {
  private final val BRIGHT_WHITE = "\u001b[97m"

  private def colorizeGuess(mask: List[(Char, LetterPosition.Value)]): String =
    BRIGHT_WHITE + BOLD + mask.map { case (letter, position) =>
      position match {
        case LetterPosition.Correct => GREEN_B + letter
        case LetterPosition.Incorrect => YELLOW_B + letter
        case LetterPosition.Missing => BLACK_B + letter
      }
    }.mkString + RESET

  private def buildMask(guess: String, secret: String): List[(Char, LetterPosition.Value)] = {
    val indexedSecret = secret.zipWithIndex.toList
    guess.zipWithIndex
      .foldLeft(List.empty[(Char, LetterPosition.Value)]) { (mask, item) =>
        val (letter, index) = item

        val letterPosition =
          if (secret(index) == letter)
            LetterPosition.Correct
          else {
            val secretLetterCount = indexedSecret.count { case (l, i) => l == letter && guess(i) != l }
            val maskLetterCount = mask.count { case (l, _) => l == letter }

            if (secretLetterCount - maskLetterCount > 0)
              LetterPosition.Incorrect
            else
              LetterPosition.Missing
          }

        (letter, letterPosition) :: mask
      }.reverse
  }

  // TODO Анализ происходит прежде чем меняется стейт. Поэтому приходится руками добавлять guess
  // Не очень это эффективно, т.к. происходит два раза. view обновляется тоже, но чуть позже
  def default(guess: Guess, secret: Guess, view: GamePlayState[Guess]): List[String] =
    (guess :: view.guesses).map { guess => colorizeGuess(buildMask(guess.value, secret.value)) }.reverse
}