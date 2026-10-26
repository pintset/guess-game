package game.number.standalone

import cats.effect.{IO, IOApp}
import engine.core.effects.Terminal
import game.number.NumberGame
import org.http4s.implicits.http4sLiteralsSyntax

object GameApp extends IOApp.Simple {
  implicit val terminal: Terminal[IO] = Terminal.console[IO]

  def run: IO[Unit] =
    // NumberGame.Console.app[IO].flatMap(_.run)
    // NumberGame.Http.distributedApp[IO](uri"http://localhost:9001").use_
    NumberGame.Ws.distributedApp[IO](uri"ws://localhost:9001").use_
}