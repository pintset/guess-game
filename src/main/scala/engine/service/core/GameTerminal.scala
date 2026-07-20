package engine.service.core

import cats._
import cats.effect.std._
import cats.implicits._

trait GameTerminal[F[_], G, R] {
  def getNextGuess: F[G]
  def showGuessResult(guessResult: R): F[Unit]
}

object GameTerminal {
  def make[F[_]: FlatMap: Console, G, R](guessParser: GuessParser[G])(implicit guessResultShow: Show[R]): GameTerminal[F, G, R] = new GameTerminal[F, G, R] {
    def getNextGuess: F[G] =
      Console[F].print("Enter your next guess: ") >>
        Console[F].readLine.map(guessParser.parse)

    def showGuessResult(guessResult: R): F[Unit] =
      Console[F].println(guessResult.show)
  }
}