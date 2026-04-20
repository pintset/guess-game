package client.model

import cats.{Id, Show}
import cats.syntax.show._

import java.util.UUID

object domain {
  case class GameSettings(minNumber: Int, maxNumber: Int)
  object GameSettings {
    val default = GameSettings(0, 50)
  }

  // Guess result feedback, report
  sealed abstract class GuessFeedback
  object GuessFeedback {
    case object Lower extends GuessFeedback
    case object Greater extends GuessFeedback
  }

  sealed abstract class GameStatus[A]
  object GameStatus {
    case object Won extends GameStatus[Nothing]
    case class Lost[A](answer: A) extends GameStatus[A]
  }

  // GuessAttemptResult, GuessAttemptDetails?
  sealed abstract class GuessResult[+A] {
    def gameIsFinished: Boolean = this match {
      case GuessResult.AttemptsAvailable => false
      case _ => true
    }
  }

  object GuessResult {
    // Количество жизней ещё не окончилось
    case object AttemptsAvailable extends GuessResult[Nothing]
    case class GameFinished[A](gameStatus: GameStatus[A]) extends GuessResult[A]
  }

  final case class GameId(uuid: UUID) extends AnyVal
  // final case class Guess(number: Int) extends AnyVal

  // final case class LiveGuess(value: Int) extends AnyVal
  final case class Game[A](attemptsLeft: Int, guesses: List[A], answer: A)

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

  // F[_] – это предполагаемый эффект. Его может не быть вообще
  // A – это тип Guess, B – это тип GuessFeedback
  // TODO Попробовать сделать как выше — зависимый тип. Пока пусть отдельно
  trait GuessAnalyzer[A, B] {
    type Feedback = B
    def analyze(guess: A, answer: A): Feedback
  }

  // case class NextGuessData(nextGuess: Int)
}
