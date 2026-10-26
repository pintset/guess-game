package game.wordle.standalone

import cats.effect.{IO, IOApp}
import engine.core.effects.Terminal
import game.wordle.Wordle
import org.http4s.implicits.http4sLiteralsSyntax

object WordleGameApp extends IOApp.Simple {
  implicit val terminal: Terminal[IO] = Terminal.console[IO]

  def run: IO[Unit] =
    // Wordle.Console.app[IO].flatMap(_.run)
    // Wordle.Http.distributedApp[IO](uri"http://localhost:9001").use_
    Wordle.Ws.distributedApp[IO](uri"http://localhost:9001").use_
    // IO.unit
}