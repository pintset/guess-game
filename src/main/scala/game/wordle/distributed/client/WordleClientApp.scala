package game.wordle.distributed.client

import cats.effect.{IO, IOApp}
import engine.core.effects.Terminal
import game.common.distributed.client.HttpGuessGameApp.HttpGuessGameAppOps
import game.wordle.Wordle
import org.http4s.implicits.http4sLiteralsSyntax

object WordleClientApp extends IOApp.Simple {
  implicit val terminal: Terminal[IO] = Terminal.console[IO]

  def run: IO[Unit] =
    // Wordle.Http.clientApp[IO](uri"http://localhost:9001").use(_.runWithRecovery).void
    IO.unit
}

