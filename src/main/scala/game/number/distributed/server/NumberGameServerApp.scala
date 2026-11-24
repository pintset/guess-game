package game.number.distributed.server

import cats.effect.{IO, IOApp}
import game.number.NumberGame
import org.http4s.implicits.http4sLiteralsSyntax

object NumberGameServerApp extends IOApp.Simple {
  def run: IO[Unit] =
    NumberGame.Remote.serverApp[IO](uri"http://localhost:9001").useForever
}