package game.number.distributed.client

import cats.effect._
import engine.core.effects.Terminal
import game.common.distributed.client.common.RemoteClient.RemoteGuessGameAppResourceOps
import game.number.NumberGame
import org.http4s.implicits.http4sLiteralsSyntax

object NumberGameClientApp extends ResourceApp.Simple {
  implicit val terminal: Terminal[IO] = Terminal.console[IO]
  private val url = uri"http://localhost:9001"

  def run: Resource[IO, Unit] =
    // NumberGame.Http.clientApp[IO](url).runWithRecovery
    NumberGame.Ws.clientApp[IO](url).runWithRecovery
}