package client.app.config

import cats.Show
import cats.implicits.toShow
import client.model.domain.GuessFeedback.{Greater, Lower}
import client.model.domain.GuessResult.{AttemptsAvailable, GameFinished}
import client.model.domain.{GameStatus, GuessFeedback, GuessResult}

//trait GameShowInstances {
//  implicit val guessResultShow: Show[GuessResult[Int]]
//}
//
//trait LiveGameShowInstances extends GameShowInstances {
//  implicit val guessFeedbackShow: Show[GuessFeedback] = Show.show {
//    case Lower => "lower"
//    case Greater => "greater"
//  }
//
//  implicit val gameStatusShow: Show[GameStatus[Int]] = Show.show {
//    case GameStatus.Won => "You won!"
//    case GameStatus.Lost(answer) => s"You lost! There are no attempts left. The answer is $answer."
//  }
//
//  implicit def guessResultShow(guessFeedback: GuessFeedback): Show[GuessResult[Int]] = Show.show {
//    case AttemptsAvailable =>
//      s"Your number is ${guessFeedback.show} than the guessed number. Try again!"
//    case GameFinished(gameStatus) => gameStatus.show
//  }
//}

object GameShowInstances {
  implicit val gameStatusShow: Show[GameStatus[Int]] = Show.show {
    case GameStatus.Won => "You won!"
    case GameStatus.Lost(answer) => s"You lost! There are no attempts left. The answer is $answer."
  }

  implicit def guessResultShow[A](implicit gameStatusShow: Show[GameStatus[A]]): Show[GuessResult[A]] = Show.show {
    case AttemptsAvailable =>
      s"Your guess was invalid. Try again!"
    case GameFinished(gameStatus) => gameStatus.show
  }

  implicit val extendedGuessResultShow: Show[GuessFeedback] = Show.show { guessFeedback =>
    s"Your number is ${guessFeedback.toString.toLowerCase} than the guessed number. Try again!"
  }
}