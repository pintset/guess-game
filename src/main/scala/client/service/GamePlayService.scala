package client.service

import cats.{Eq, Id}
import cats.data._
import cats.implicits.catsSyntaxEq
import client.model.domain.GuessResult.GameFinished
import client.model.domain.{GameStatus, GuessAnalyzer, GuessFeedback, GuessResult}
import client.service.GamePlayService.{GamePlayOp, GamePlayState}

trait GamePlayService[F[_], A] {
  private type Guess = A

  def guess(guessVal: Guess): F[GuessResult]
}

object GamePlayService {
  // G is fixed (Guess), A is Any – any type
  //type GamePlayOp[G, A] = State[GamePlayState[G], A]
  // type GamePlayInOp[A] = GamePlayOp[Int, A]

  // A – Guess Type
  // B – выходной тип любой
  type GamePlayOp[A, B] = State[GamePlayState[A], B]

  // GamePlayService должен модифицировать вот этот стейт
  // TODO attemptsLeft setting
  case class GamePlayState[A](attemptsLeft: Int, guesses: List[A], answer: A) {
    def addGuess(guess: A): GamePlayState[A] =
      copy(attemptsLeft = attemptsLeft - 1, guesses = guess :: guesses)
  }
}

// TODO. Вынести логику отдельно. AI подсказал интересный подход
// TODO. Rename: StepResult
// Тут логика для любой игры общая. Частное вынесено в GuessAnalyzer и Eq
class LiveGamePlayService[A: Eq](implicit analyzer: GuessAnalyzer[A]) extends GamePlayService[GamePlayOp[A, *], A] {
  override def guess(guessVal: A): GamePlayOp[A, GuessResult] = {
    State { gamePlay =>
      val gameResult =
        if (gamePlay.answer === guessVal)
          GuessResult.GameFinished(GameStatus.Won)
        else if (gamePlay.attemptsLeft == 0) {
          GuessResult.GameFinished(GameStatus.Lost(gamePlay.answer))
        } else {
          val feedback = analyzer.analyze(guessVal, gamePlay.answer)
          GuessResult.AttemptsAvailable(feedback)
        }

      (gamePlay.addGuess(guessVal), gameResult)
    }
  }
}