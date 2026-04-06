package client.model

import cats.Show
import cats.syntax.show._

import java.util.UUID

object domain {
  // Guess result feedback, report
  sealed abstract class GuessFeedback
  object GuessFeedback {
    case object Lower extends GuessFeedback
    case object Greater extends GuessFeedback
  }

  sealed abstract class GameStatus

  object GameStatus {
    case object Won extends GameStatus
    case class Lost(answer: Int) extends GameStatus
  }

  // GuessAttemptResult, GuessAttemptDetails?
  sealed abstract class GuessResult
  object GuessResult {
    // Количество жизней ещё не окончилось
    case class AttemptsAvailable(guessFeedback: GuessFeedback) extends GuessResult
    case class GameFinished(gameStatus: GameStatus) extends GuessResult
  }

  final case class GameId(uuid: UUID) extends AnyVal
  final case class Guess(number: Int) extends AnyVal

  // final case class Game(attemptsLeft: Int, guesses: List[Guess], answer: Int)
}
