package client.service

import cats._
import cats.effect._

import cats.implicits._
import cats.effect.implicits._

import cats.effect.std.Console
import client.model.domain.GuessResult

trait GameTerminal[F[_], A, B] {
  private type Guess = A
  // TODO Ограничение на _, чтобы оно было как минимум Guess (по иерархии, элемент множества)
  private type GuessResult[_] = B

  def getNextGuess: F[Guess]
  def showGuessResult(guessResult: GuessResult[Guess]): F[Unit]
}

object GameTerminal {
  def apply[F[_]: Monad: Console](implicit guessResultShow: Show[GuessResult[Int]]): GameTerminal[F, Int, GuessResult[Int]] = new GameTerminal[F, Int, GuessResult[Int]] {
    override def getNextGuess: F[Guess] =
      Console[F].print("Enter your next guess: ") >>
        Console[F].readLine.map(_.toInt)

    override def showGuessResult(guessResult: GuessResult[Guess]): F[Unit] =
      Console[F].println(guessResult.show)
  }
}