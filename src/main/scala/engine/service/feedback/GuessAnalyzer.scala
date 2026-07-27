package engine.service.feedback

import cats.{Applicative, Apply, Semigroupal}
import cats.implicits._
import engine.service.core.GamePlay.GamePlayState
import game.number.standalone.app.Configuration.G

// F[_] – это предполагаемый эффект. Его может не быть вообще
// A – это тип Guess, B – это тип GuessFeedback
// TODO Попробовать сделать как выше — зависимый тип. Пока пусть отдельно
// TODO Везде поменять типы так,чтобы выходные всегда были последними. Т.е. сначала список входных, потом выходны

trait GuessAnalyzer[G, V, R] {
  def analyze(guess: G, secret: G, view: V): R
}

// For automatic instances
// type GuessAnalyzer[G, V, R] = Reader[(G, G, V), R]

object GuessAnalyzer {
  implicit def applyInstance[G, V] = new Apply[GuessAnalyzer[G, V, *]] {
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

  // Simply provides automatic `map` due to Applicative is a Functor. But `pure` needs to be specified
//  implicit def applicativeInstance[G, V] = new Applicative[GuessAnalyzer[G, V, *]] {
//    def pure[R](r: R): GuessAnalyzer[G, V, R] = (_, _, _) => r
//
//    def ap[R1, R2](ff: GuessAnalyzer[G, V, R1 => R2])(fR1: GuessAnalyzer[G, V, R1]): GuessAnalyzer[G, V, R2] =
//      (guess, secret, view) => {
//        val r1 = fR1.analyze(guess, secret, view)
//        val r1toR2 = ff.analyze(guess, secret, view)
//        r1toR2(r1)
//      }
//  }
}