package game.number.distributed.client

import cats.effect._
import engine.core.effects.Terminal
import game.common.distributed.client.common.RemoteClient.{RemoteGuessGameAppOps, RemoteGuessGameAppResourceOps}
import game.number.NumberGame
import org.http4s.implicits.http4sLiteralsSyntax

object ClientApp extends IOApp.Simple {
  implicit val terminal: Terminal[IO] = Terminal.console[IO]

  def run: IO[Unit] =
    // NumberGame.Http.clientApp[IO](uri"http://localhost:9001").use(_.runWithRecovery).void
    // NumberGame.Ws.clientApp[IO](uri"ws://localhost:9001").use(_.runWithRecovery).void
    NumberGame.Ws.clientApp[IO](uri"ws://localhost:9001").runWithRecovery
}