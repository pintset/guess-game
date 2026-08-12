package engine.service.core

import cats._
import cats.effect.std._
import cats.implicits._

trait GameTerminal[F[_], G, R] {
  def getNextGuess: F[G]
  def showGuessResult(guessResult: R): F[Unit]
}

object GameTerminal {
  def make[F[_]: MonadThrow: Console, G, R](guessParser: GuessParser[F, G])(implicit guessResultShow: Show[R]): GameTerminal[F, G, R] = new GameTerminal[F, G, R] {
    def getNextGuess: F[G] =
      (Console[F].print("Enter your guess: ") >> Console[F].readLine >>= guessParser.parse).handleErrorWith { e =>
        val msg = Option(e.getMessage)
          .fold("Input processing error. Try again")(m => s"Input processing error: $m. Try again")

        Console[F].println(msg) >> getNextGuess
      }

    def showGuessResult(guessResult: R): F[Unit] =
      Console[F].println(guessResult.show)
  }

//  final class PartiallyApplied[F[_]](val dummy: Boolean = true) extends AnyVal {
//    def apply[G, R](guessParser: GuessParser[G])(implicit FM: FlatMap[F], C: Console[F], guessResultShow: Show[R]): GameTerminal[F, G, R] = new GameTerminal[F, G, R] {
//      def getNextGuess: F[G] =
//        Console[F].print("Enter your next guess: ") >>
//          Console[F].readLine.map(guessParser.parse)
//
//      def showGuessResult(guessResult: R): F[Unit] =
//        Console[F].println(guessResult.show)
//    }
//  }
//
//  def make[F[_]] = new PartiallyApplied[F]
}