package engine.service.core

import cats._
import cats.effect.std._
import cats.implicits._

trait GameTerminal[F[_], A, B[_]] {
  type Guess = A
  type GuessResult = B[Guess]

  def getNextGuess: F[Guess]
  def showGuessResult(guessResult: GuessResult): F[Unit]
}

object GameTerminal {
  def make[F[_]: FlatMap: Console, Guess, GuessResult[_]](parse: String => Guess)(implicit guessResultShow: Show[GuessResult[Guess]]): GameTerminal[F, Guess, GuessResult] = new GameTerminal[F, Guess, GuessResult] {
    override def getNextGuess: F[Guess] =
      Console[F].print("Enter your next guess: ") >>
        Console[F].readLine.map(parse)

    override def showGuessResult(guessResult: GuessResult): F[Unit] =
      Console[F].println(guessResult.show)
  }
}
