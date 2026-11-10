package game.number.distributed.server

import cats.effect.{IO, IOApp}
import game.number.NumberGame
import org.http4s.implicits.http4sLiteralsSyntax

object ServerApp extends IOApp.Simple {
  def run: IO[Unit] =
    // NumberGame.Http.serverApp[IO](uri"http://localhost:9001").useForever
    NumberGame.Ws.serverApp[IO](uri"http://localhost:9001").useForever
}