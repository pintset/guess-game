package game.wordle.standalone.service

import engine.service.core.GamePlay.GamePlayState
import engine.service.feedback.GuessAnalyzer
import game.wordle.standalone.model.domain.LetterPosition

import scala.Console.{BLACK_B, BOLD, GREEN_B, RESET, YELLOW_B}

object WordlyGameGuessAnalyzer {
  def make = new GuessAnalyzer[String, GamePlayState[String], List[String]] {
    final val BRIGHT_WHITE = "\u001b[97m"
    def colorizeGuess(mask: List[(Char, LetterPosition.Value)]): String =
      BRIGHT_WHITE + BOLD + mask.map { case (letter, position) =>
        position match {
          case LetterPosition.Correct => GREEN_B + letter
          case LetterPosition.Incorrect => YELLOW_B + letter
          case LetterPosition.Missing => BLACK_B + letter
        }
      }.mkString + RESET

    def buildMask(guess: String, secret: String): List[(Char, LetterPosition.Value)] = {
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

    def analyze(guess: String, secret: String, view: GamePlayState[String]): List[String] =
      view.guesses.map { guess => colorizeGuess(buildMask(guess, secret)) }.reverse
  }
}