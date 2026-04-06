package client.service

import cats.data._
import client.model.domain.GuessResult.GameFinished
import client.model.domain.{GameStatus, Guess, GuessFeedback, GuessResult}
import client.service.GamePlayService.{GamePlayOp, GamePlayState}

trait GamePlayService[F[_]] {
  def guess(number: Int): F[GuessResult]
}

object GamePlayService {
  type GamePlayOp[A] = State[GamePlayState, A]

  // GamePlayService должен модифицировать вот этот стейт
  case class GamePlayState(attemptsLeft: Int, guesses: List[Guess], answer: Int) {
    def addGuess(number: Int): GamePlayState =
      copy(attemptsLeft = attemptsLeft - 1, guesses = Guess(number) :: guesses)
  }
}

// TODO. Вынести логику отдельно. AI подсказал интересный подход
// TODO. Rename: StepResult
trait LiveGamePlayService extends GamePlayService[GamePlayOp] {
  override def guess(number: Int): GamePlayOp[GuessResult] =
    State { gamePlay =>
      val gameResult =
        if (gamePlay.answer == number)
          GuessResult.GameFinished(GameStatus.Won)
        else if (gamePlay.attemptsLeft == 0) {
          GuessResult.GameFinished(GameStatus.Lost(gamePlay.answer))
        } else {
          val feedback =
            if (gamePlay.answer < number) GuessFeedback.Lower
            else GuessFeedback.Greater
          GuessResult.AttemptsAvailable(feedback)
        }

      (gamePlay.addGuess(number), gameResult)
    }
}