package engine.core.services

import cats._
import cats.effect.Ref
import cats.implicits._
import engine.core.services.GuessAnalyzer.GuessAnalyzer

trait GamePlay[F[_], G, R] {
  def makeGuess(guess: G): F[R]
}

object GamePlay {
  case class GamePlayState[A](attemptsLeft: Int, guesses: List[A]) {
    def addGuess(guess: A): GamePlayState[A] =
      copy(attemptsLeft = attemptsLeft - 1, guesses = guess :: guesses)
  }

  object GamePlayState {
    def initial[A](numberOfAttempts: Int) = GamePlayState[A](numberOfAttempts - 1, List.empty)
  }

  def make[F[_]: Functor: Ref.Make, G, R](
    secret: G,
    numberOfAttempts: Int,
    analyze: GuessAnalyzer[G, GamePlayState[G], R]
  ): F[GamePlay[F, G, R]] =
    Ref.of[F, GamePlayState[G]](GamePlayState.initial(numberOfAttempts)).map { ref =>
      guess =>
        ref.modify { state =>
          val result = analyze(guess, secret, state)
          val updatedState = state.addGuess(guess)
          (updatedState, result)
        }
    }
}