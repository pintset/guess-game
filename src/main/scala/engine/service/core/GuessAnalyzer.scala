package engine.service.core

import cats.Apply

trait GuessAnalyzer[G, V, R] {
  def analyze(guess: G, secret: G, view: V): R
}

object GuessAnalyzer {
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