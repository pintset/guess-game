package client.service

import cats.data._
import client.model.domain.{GameResult, Guess, GuessResult}
import client.service.GamePlayService.{GamePlayOp, GamePlayState}

trait GamePlayService[F[_]] {
  def guess(number: Int): F[GameResult]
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
// TODO Rename: StepResult
trait LiveGamePlayService extends GamePlayService[GamePlayOp] {
  override def guess(number: Int): GamePlayOp[GameResult] =
    State { gamePlay =>
      val gameResult =
        if (gamePlay.answer == number)
          GameResult.YouWon
        else if (gamePlay.attemptsLeft == 0)
          GameResult.GameOver(gamePlay.answer)
        else if (gamePlay.answer < number)
          GameResult.YouHaveMoreAttempts(GuessResult.Lower)
        else
          GameResult.YouHaveMoreAttempts(GuessResult.Greater)

      (gamePlay.addGuess(number), gameResult)
    }
}