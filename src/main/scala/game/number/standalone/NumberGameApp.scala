package game.number.standalone

import cats.effect.{IO, Resource, ResourceApp}
import engine.core.effects.Terminal
import game.number.NumberGame
import org.http4s.implicits.http4sLiteralsSyntax

object NumberGameApp extends ResourceApp.Simple {
  implicit val terminal: Terminal[IO] = Terminal.console[IO]
  private val url = uri"http://localhost:9001"

  def run: Resource[IO, Unit] =
    // Resource.eval(NumberGame.Console.app[IO].flatMap(_.run))
    // NumberGame.Http.distributedApp[IO](url)
    NumberGame.Ws.distributedApp[IO](url)
}