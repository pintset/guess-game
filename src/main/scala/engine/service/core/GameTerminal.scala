package engine.service.core

import cats._
import cats.effect.std._
import cats.implicits._

trait GameTerminal[F[_], A, B] {
  type Guess = A
  type GuessResult = B

  def getNextGuess: F[Guess]
  def showGuessResult(guessResult: GuessResult): F[Unit]
}

object GameTerminal {
  def make[F[_]: FlatMap: Console, Guess, GuessResult](parse: String => Guess)(implicit guessResultShow: Show[GuessResult]): GameTerminal[F, Guess, GuessResult] = new GameTerminal[F, Guess, GuessResult] {
    override def getNextGuess: F[Guess] =
      Console[F].print("Enter your next guess: ") >>
        Console[F].readLine.map(parse)

    override def showGuessResult(guessResult: GuessResult): F[Unit] =
      Console[F].println(guessResult.show)
  }
}
