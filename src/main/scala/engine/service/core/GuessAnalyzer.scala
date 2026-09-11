package engine.service.core

import cats.implicits.catsSyntaxEq
import cats.{Apply, Eq}
import engine.core.domain.{GameResult, GuessResult}
import engine.service.core.GamePlay.GamePlayState

trait GuessAnalyzer[G, V, R] {
  def analyze(guess: G, secret: G, view: V): R
}

// TODO Может даже это лучше сделать программой, но пока пусть так
// Я ведь тут все параметры передаю. Тут — чистая статика. Чистая статическая функция, без стейта. Которой ничего не нужно.
object GuessAnalyzer {
  def make[G: Eq]: GuessAnalyzer[G, GamePlayState[G], GuessResult[G]] = new GuessAnalyzer[G, GamePlayState[G],  GuessResult[G]] {
    def analyze(guess: G, secret: G, view: GamePlayState[G]): GuessResult[G] =
      if (secret === guess)
        GuessResult.GameFinished(GameResult.Won)
      else if (view.attemptsLeft == 0)
        GuessResult.GameFinished(GameResult.Lost(secret))
      else
        GuessResult.AttemptsAvailable
  }

  // (Multiplicative) Semigroupal + Functor (so you can do manipulations inside F)
  implicit def applyInstance[G, V]: Apply[GuessAnalyzer[G, V, *]] = new Apply[GuessAnalyzer[G, V, *]] {
    def ap[R1, R2](ff: GuessAnalyzer[G, V, R1 => R2])(fR1: GuessAnalyzer[G, V, R1]): GuessAnalyzer[G, V, R2] =
      (guess, secret, view) => {
        val r1 = fR1.analyze(guess, secret, view)
        val r1toR2 = ff.analyze(guess, secret, view)
        r1toR2(r1)
      }

    def map[R1, R2](fR1: GuessAnalyzer[G, V, R1])(f: R1 => R2): GuessAnalyzer[G, V, R2] =
      // (fR1.analyze _).curried.andThen(f)
      (guess, secret, view) => f(fR1.analyze(guess, secret, view))
  }
}