package engine.service.core

import cats._
import cats.effect.std._
import cats.implicits._

trait GameTerminal[F[_], Guess, GuessResult] {
  def getNextGuess: F[Guess]
  def showGuessResult(guessResult: GuessResult): F[Unit]
}

object GameTerminal {
  def make[F[_]: FlatMap: Console, Guess, GuessResult](implicit guessParser: GuessParser[Guess], guessResultShow: Show[GuessResult]): GameTerminal[F, Guess, GuessResult] = new GameTerminal[F, Guess, GuessResult] {
    override def getNextGuess: F[Guess] =
      Console[F].print("Enter your next guess: ") >>
        Console[F].readLine.map(guessParser.parse)

    override def showGuessResult(guessResult: GuessResult): F[Unit] =
      Console[F].println(guessResult.show)
  }
}
