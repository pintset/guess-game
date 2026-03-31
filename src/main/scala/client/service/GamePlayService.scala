package client.service

import cats.data._
import client.model.domain.{Guess, GuessResult}
import client.service.GamePlayService.{GamePlayOp, GamePlayState}

trait GamePlayService {
  val gamePlayService: Service

  trait Service {
    def guess(number: Int): GamePlayOp[GuessResult]
  }
}

object GamePlayService {
  type GamePlayOp[A] = State[GamePlayState, A]

  // GamePlayService должен модифицировать вот этот стейт
  case class GamePlayState(attemptsLeft: Int, guesses: List[Guess], answer: Int) {
    def addGuess(number: Int): GamePlayState =
      copy(attemptsLeft = attemptsLeft - 1, guesses = Guess(number) :: guesses)
  }
}

trait LiveGamePlayService extends GamePlayService {
  override val gamePlayService: Service = number =>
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