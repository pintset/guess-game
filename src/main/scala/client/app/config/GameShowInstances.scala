package client.app.config

import cats.Show
import cats.implicits.toShow
import client.model.domain.GuessFeedback.{Greater, Lower}
import client.model.domain.GuessResult.{AttemptsAvailable, GameFinished}
import client.model.domain.{GameStatus, GuessFeedback, GuessResult}

trait GameShowInstances {
  implicit val guessResultShow: Show[GuessResult]
}

trait LiveGameShowInstances extends GameShowInstances {
  implicit val guessFeedbackShow: Show[GuessFeedback] = Show.show {
    case Lower => "lower"
    case Greater => "greater"
  }

  implicit val gameStatusShow: Show[GameStatus] = Show.show {
    case GameStatus.Won => "You won!"
    case GameStatus.Lost(answer) => s"You lost! There are no attempts left. The answer is $answer."
  }

  implicit val guessResultShow: Show[GuessResult] = Show.show {
    case AttemptsAvailable(guessFeedback: GuessFeedback) =>
      s"Your number is ${guessFeedback.show} than the guessed number. Try again!"
    case GameFinished(gameStatus) => gameStatus.show
  }
}

