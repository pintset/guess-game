package client.service

import cats.data._
import client.model.domain.{Guess, GuessResult}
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
trait LiveGamePlayService extends GamePlayService[GamePlayOp] {
  override def guess(number: Int): GamePlayOp[GuessResult] =
    State { gamePlay =>
      val guessResult =
        gamePlay.answer match {
          case `number` => GuessResult.Equal
          case number if number < gamePlay.answer => GuessResult.Lower
          case _ => GuessResult.Greater
        }

      (gamePlay.addGuess(number), guessResult)
    }
}