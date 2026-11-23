package game.wordle.distributed.server

import cats.effect.{IO, IOApp}
import game.wordle.Wordle
import org.http4s.implicits.http4sLiteralsSyntax

object WordleServerApp extends IOApp.Simple {
  def run: IO[Unit] =
    Wordle.Remote.serverApp[IO](uri"http://localhost:9001").useForever
    // IO.unit
}