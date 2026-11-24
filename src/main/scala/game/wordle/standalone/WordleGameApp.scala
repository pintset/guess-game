package game.wordle.standalone

import cats.effect.{IO, Resource, ResourceApp}
import engine.core.effects.Terminal
import game.wordle.Wordle
import org.http4s.implicits.http4sLiteralsSyntax

object WordleGameApp extends ResourceApp.Simple {
  implicit val terminal: Terminal[IO] = Terminal.console[IO]
  private val url = uri"http://localhost:9001"

  def run: Resource[IO, Unit] =
    // Resource.eval(Wordle.Console.app[IO].flatMap(_.run))
    // Wordle.Http.distributedApp[IO](url)
    Wordle.Ws.distributedApp[IO](url)
}