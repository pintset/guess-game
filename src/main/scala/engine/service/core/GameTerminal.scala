package engine.service.core

import cats._
import cats.effect.std._
import cats.implicits._
import engine.core.{GameModule, GuessGameApp}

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

  def makeFromModule[F[_]: FlatMap: Console, M <: GameModule](guessParser: GuessParser[M#Guess])(implicit guessResultShow: Show[M#GuessResult]): GameTerminal[F, M#Guess, M#GuessResult] =
    make(guessParser)

//  def makeFromApp[F[_]:  FlatMap: Console, G, R](app: GuessGameApp[F] { type Guess = G; type GuessResult = R })(parser: String => G)(implicit guessResultShow: Show[R]) = {
//    val guessParser: GuessParser[G] = parser(_)
//    GameTerminal.make[F, G, R](guessParser)
//  }
}