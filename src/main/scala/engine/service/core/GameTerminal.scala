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
    override def getNextGuess: F[G] =
      Console[F].print("Enter your next guess: ") >>
        Console[F].readLine.map(guessParser.parse)

    override def showGuessResult(guessResult: R): F[Unit] =
      Console[F].println(guessResult.show)
  }

  class PartiallyApplied[F[_]: FlatMap: Console] {
    def apply[G, R: Show](guessParser: GuessParser[G]): GameTerminal[F, G, R] =
      make[F, G, R](guessParser)
  }

  def makeF[F[_]: FlatMap: Console] = new PartiallyApplied[F]
}

//trait GameTerminal2[F[_], P <: GameProtocol] {
//  def getNextGuess: F[P#Guess]
//  def showGuessResult(guessResult: P#GuessResult): F[Unit]
//}
//
//object GameTerminal2 {
//  def make[F[_]: FlatMap: Console, P <: GameProtocol](guessParser: GuessParser[P#Guess])(implicit guessResultShow: Show[P#GuessResult]): GameTerminal2[F, P] = new GameTerminal2[F, P] {
//    override def getNextGuess: F[P#Guess] =
//      Console[F].print("Enter your next guess: ") >>
//        Console[F].readLine.map(guessParser.parse)
//
//    override def showGuessResult(guessResult: P#GuessResult): F[Unit] =
//      Console[F].println(guessResult.show)
//  }
//}