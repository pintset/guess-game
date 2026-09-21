package engine.core.services

import cats._
import cats.implicits._
import engine.core.effects.Terminal

trait GameTerminal[F[_], G, R] {
  def getGuess: F[G]
  def displayGuessResult(guessResult: R): F[Unit]
}

object GameTerminal {
  def make[F[_]: MonadThrow: Terminal, G, R: Show](
    guessParser: GuessParser[F, G]
  ): GameTerminal[F, G, R] = new GameTerminal[F, G, R] {
    def getGuess: F[G] =
      (Terminal[F].print("Enter your guess: ") >> Terminal[F].readLine >>= guessParser.parse).handleErrorWith { e =>
        val msg = Option(e.getMessage)
          .fold("Input processing error. Try again")(m => s"Input processing error: $m. Try again")

        Terminal[F].printLine(msg) >> getGuess
      }

    def displayGuessResult(guessResult: R): F[Unit] =
      Terminal[F].printLine(guessResult.show)
  }
}