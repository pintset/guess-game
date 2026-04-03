package client.model

import java.util.UUID

object domain {
  sealed abstract class GuessResult
  object GuessResult {
    case object Lower extends GuessResult
    case object Greater extends GuessResult
    case object Equal extends GuessResult
  }

  final case class GameId(uuid: UUID) extends AnyVal
  final case class Guess(number: Int) extends AnyVal

  // final case class Game(attemptsLeft: Int, guesses: List[Guess], answer: Int)
}
