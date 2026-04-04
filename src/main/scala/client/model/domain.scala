package client.model

import cats.Show

import java.util.UUID

object domain {
  sealed abstract class GuessResult
  object GuessResult {
    case object Lower extends GuessResult
    case object Greater extends GuessResult

    implicit val guessResultShow: Show[GuessResult] = Show.show {
      case Lower => "Your number is lower than the guessed number"
      case Greater => "Your number is greater than the guessed number"
    }
  }

  sealed abstract class GameResult
  object GameResult {
    // Количество жизней ещё не окончилось
    case class YouHaveMoreAttempts(previousStepResult: GuessResult) extends GameResult
    case object YouWon extends GameResult
    case class GameOver(correctAnswer: Int) extends GameResult

    implicit def gameResultShow(implicit S: Show[GuessResult]): Show[GameResult] = Show.show {
      case YouHaveMoreAttempts(previousStepResult) =>
        S.show(previousStepResult) + "\n" + "Try again!"
      case YouWon =>
        "You won!"
      case GameOver(correctAnswer) =>
        s"You lost!. There are no attempts left. The correct answer is $correctAnswer"
    }
  }

  final case class GameId(uuid: UUID) extends AnyVal
  final case class Guess(number: Int) extends AnyVal

  // final case class Game(attemptsLeft: Int, guesses: List[Guess], answer: Int)
}
