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

  sealed abstract class GameStatus

  object GameStatus {
    case object Won extends GameStatus
    case class Lost[A](answer: A) extends GameStatus
  }

  // GuessAttemptResult, GuessAttemptDetails?
  sealed abstract class GuessResult
  object GuessResult {
    // Количество жизней ещё не окончилось
    case class AttemptsAvailable[A](guessFeedback: A) extends GuessResult
    case class GameFinished(gameStatus: GameStatus) extends GuessResult
  }

  final case class GameId(uuid: UUID) extends AnyVal
  // final case class Guess(number: Int) extends AnyVal

  // final case class LiveGuess(value: Int) extends AnyVal
  final case class Game[A](attemptsLeft: Int, guesses: List[A], answer: A)

  // F[_] – это предполагаемый эффект. Его может не быть вообще
  // A – это тип Guess, B – это тип GuessFeedback
  trait GuessAnalyzer[A] {
    type Feedback
    def analyze(guess: A, answer: A): Feedback
  }

  object GuessAnalyzer {
    // Это alias. Чтобы удобнее указать тип для имплисита intGuessAnalyzer
    type Aux[A, R] = GuessAnalyzer[A] { type Feedback = R }

    implicit val intGuessAnalyzer: Aux[Int, GuessFeedback] = new GuessAnalyzer[Int] {
      override type Feedback = GuessFeedback

      override def analyze(guess: Int, answer: Int): GuessFeedback =
        if (answer < guess) GuessFeedback.Lower
        else GuessFeedback.Greater
    }
  }
}
