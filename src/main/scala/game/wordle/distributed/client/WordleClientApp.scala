package game.wordle.distributed.client

import cats.effect.{IO, Resource, ResourceApp}
import engine.core.effects.Terminal
import game.common.distributed.client.common.RemoteClient.RemoteGuessGameAppResourceOps
import game.wordle.Wordle
import org.http4s.implicits.http4sLiteralsSyntax

object WordleClientApp extends ResourceApp.Simple {
  implicit val terminal: Terminal[IO] = Terminal.console[IO]
  private val url = uri"ws://localhost:9001"

  def run: Resource[IO, Unit] =
    // Wordle.Http.clientApp[IO](url).runWithRecovery
    Wordle.Ws.clientApp[IO](url).runWithRecovery
}