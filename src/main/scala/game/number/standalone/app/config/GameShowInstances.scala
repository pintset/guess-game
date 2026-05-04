package game.number.standalone.app.config

import cats.Show
import cats.implicits.toShow
import game.number.standalone.model.domain.GuessNumberGameFeedback
import game.number.standalone.model.domain.GuessNumberGameFeedback.{Greater, Lower}
import engine.core.domain.{GameResult, GuessResult}
import engine.core.domain.GuessResult.GameFinished
import engine.service.core.GameStatus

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
  implicit val extendedGuessResultShow: Show[GuessNumberGameFeedback] = Show.show { guessFeedback =>
    s"Your number is ${guessFeedback.toString.toLowerCase} than the guessed number. Try again!"
  }
}