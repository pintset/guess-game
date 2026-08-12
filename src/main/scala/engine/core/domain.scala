package engine.core

import cats.Show
import cats.implicits.toShow

import engine.service.core.GameStatus

import java.util.UUID

object domain {
  sealed abstract class GameResult[+A]

  object GameResult {
    case object Won extends GameResult[Nothing]
    case class Lost[Guess](answer: Guess) extends GameResult[Guess]

    implicit def gameResultShow[A: Show]: Show[GameResult[A]] = Show.show {
      case GameResult.Won => "You won!"
      case GameResult.Lost(answer) => s"You lost! There are no attempts left. The answer is ${answer.show}."
    }
  }

  ///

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
    case class GameFinished[Guess](gameResult: GameResult[Guess]) extends GuessResult[Guess]

    // TODO Попробуй перейти на фиксированный GuessResult из данного файла
    // TODO Это может позволить убрать тебе имплисит внизу.
    // TODO Тогда ты обопрёшься на фиксированный тип GuessResult[A]
    // С другой стороны, как вариант, ты вообще можешь отказаться почти от всех типов,
    // и определить всё трейтами вроде GameStatus. А уже их конкретные реализации дадут
    // тебе возможность меня всё ровно как ты хочешь.
    implicit def gameStatus[A]: GameStatus[GuessResult[A]] = _.gameIsFinished

    implicit def guessResultShow[A: Show]: Show[GuessResult[A]] = Show.show {
      case GuessResult.AttemptsAvailable => s"Your guess was invalid. Try again!"
      case GuessResult.GameFinished(gameResultShow) => gameResultShow.show
    }
  }

  ///

  final case class GameId(uuid: UUID) extends AnyVal
}