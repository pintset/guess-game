package engine.core.services

import cats._
import cats.effect.std._
import cats.implicits._

trait GameTerminal[F[_], G, R] {
  def getGuess: F[G]
  def displayGuessResult(guessResult: R): F[Unit]
}

object GameTerminal {
  def make[F[_]: MonadThrow: Console, G, R: Show](
    guessParser: GuessParser[F, G]
  ): GameTerminal[F, G, R] = new GameTerminal[F, G, R] {
    def getGuess: F[G] =
      (Console[F].print("Enter your guess: ") >> Console[F].readLine >>= guessParser.parse).handleErrorWith { e =>
        val msg = Option(e.getMessage)
          .fold("Input processing error. Try again")(m => s"Input processing error: $m. Try again")

        Console[F].println(msg) >> getGuess
      }

    def displayGuessResult(guessResult: R): F[Unit] =
      Console[F].println(guessResult.show)
  }
}