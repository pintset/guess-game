package client.service

import cats._
import cats.effect._
import cats.implicits._
import cats.effect.implicits._
import cats.effect.std.Console
import cats.mtl.Ask
import client.model.domain.GuessResult

trait GameTerminal[F[_], A, B[_]] {
  type Guess = A
  type GuessResult = B[Guess]

  def getNextGuess: F[Guess]
  def showGuessResult(guessResult: GuessResult): F[Unit]
}

object GameTerminal {
  def apply[F[_]: FlatMap: Console, Guess, GuessResult[_]](parse: String => Guess)(implicit guessResultShow: Show[GuessResult[Guess]]): GameTerminal[F, Guess, GuessResult] = new GameTerminal[F, Guess, GuessResult] {
    override def getNextGuess: F[Guess] =
      Console[F].print("Enter your next guess: ") >>
        Console[F].readLine.map(parse)

    override def showGuessResult(guessResult: GuessResult): F[Unit] =
      Console[F].println(guessResult.show)
  }
}

object GameTerminalWithFeedback {
  def apply[F[_]: Monad: Console: Ask[*[_], Feedback], Guess, Feedback](gameTerminal: GameTerminal[F, Guess, GuessResult])(implicit feedbackShow: Show[Feedback]): GameTerminal[F, Guess, GuessResult] = new GameTerminal[F, Guess, GuessResult] {
    override def getNextGuess: F[Guess] =
      gameTerminal.getNextGuess

    override def showGuessResult(guessResult: GuessResult): F[Unit] =
      Monad[F]
        .pure(guessResult.gameIsFinished)
        .ifM(
          gameTerminal.showGuessResult(guessResult),
          Ask.ask >>= { feedback => Console[F].println(feedback.show) }
        )
  }
}