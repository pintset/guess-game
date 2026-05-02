package client.model

import cats.{Id, Show}
import cats.syntax.show._
import client.service

import java.util.UUID

object domain {
  case class GuessNumberGameSettings(minNumber: Int, maxNumber: Int)
  object GuessNumberGameSettings {
    val default = GuessNumberGameSettings(0, 50)
  }

  // Это Feedback, но это конкретный фиксированный Feedback под конкретную игру. Остаётся здесь
  // Т.е. у engine.feedback пока что своего домена нет
  // Guess result feedback, report
  sealed abstract class GuessNumberGameFeedback
  object GuessNumberGameFeedback {
    case object Lower extends GuessNumberGameFeedback
    case object Greater extends GuessNumberGameFeedback
  }

  // final case class Guess(number: Int) extends AnyVal

  // final case class LiveGuess(value: Int) extends AnyVal
  // final case class Game[A](attemptsLeft: Int, guesses: List[A], answer: A)

//  // F[_] – это предполагаемый эффект. Его может не быть вообще
//  // A – это тип Guess, B – это тип GuessFeedback
//  trait GuessAnalyzer[A] {
//    type Feedback
//    def analyze(guess: A, answer: A): Feedback
//  }
//
//  object GuessAnalyzer {
//    // Это alias. Чтобы удобнее указать тип для имплисита intGuessAnalyzer
//    type Aux[A, R] = GuessAnalyzer[A] { type Feedback = R }
//
//    implicit val intGuessAnalyzer: Aux[Int, GuessFeedback] = new GuessAnalyzer[Int] {
//      override type Feedback = GuessFeedback
//
//      override def analyze(guess: Int, answer: Int): GuessFeedback =
//        if (answer < guess) GuessFeedback.Lower
//        else GuessFeedback.Greater
//    }
//  }

  // case class NextGuessData(nextGuess: Int)
}
