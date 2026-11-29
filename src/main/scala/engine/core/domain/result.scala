package engine.core.domain

import cats.Show
import cats.implicits.toShow

object result {
  sealed abstract class GameResult[+G]

  object GameResult {
    case object Won                extends GameResult[Nothing]
    case class  Lost[G](secret: G) extends GameResult[G]

    implicit def gameResultShow[G: Show]: Show[GameResult[G]] = Show.show {
      case GameResult.Won          => "You won!"
      case GameResult.Lost(secret) => s"You lost! There are no attempts left. The secret was: ${secret.show}."
    }
  }

  sealed abstract class GuessResult[+G] {
    def gameIsFinished: Boolean = this != GuessResult.AttemptsAvailable
  }

  object GuessResult {
    case object AttemptsAvailable                          extends GuessResult[Nothing]
    case class  GameFinished[G](gameResult: GameResult[G]) extends GuessResult[G]

    implicit def gameStatus[G]: GameStatus[GuessResult[G]] = _.gameIsFinished

    implicit def guessResultShow[G: Show]: Show[GuessResult[G]] = Show.show {
      case GuessResult.AttemptsAvailable            => s"Your guess was invalid. Try again!"
      case GuessResult.GameFinished(gameResultShow) => gameResultShow.show
    }

    implicit class GuessResultOps[GuessResult](private val guessResult: GuessResult) extends AnyVal {
      def gameIsFinished(implicit gameStatus: GameStatus[GuessResult]): Boolean =
        gameStatus.gameIsFinished(guessResult)
    }
  }
}