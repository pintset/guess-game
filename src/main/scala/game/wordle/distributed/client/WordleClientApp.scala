package game.wordle.distributed.client

import cats.effect.{IO, IOApp}
import engine.core.effects.Terminal
import game.common.distributed.client.common.RemoteClient.RemoteGuessGameAppResourceOps
import game.wordle.Wordle
import org.http4s.implicits.http4sLiteralsSyntax

object WordleClientApp extends IOApp.Simple {
  implicit val terminal: Terminal[IO] = Terminal.console[IO]

  def run: IO[Unit] =
    // Wordle.Http.clientApp[IO](uri"ws://localhost:9001").runWithRecovery
    Wordle.Ws.clientApp[IO](uri"ws://localhost:9001").runWithRecovery
    // IO.unit
}