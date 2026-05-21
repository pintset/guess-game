package game.number.distributed.client

import cats._
import cats.implicits._
import cats.effect._
import cats.effect.implicits._
import cats.effect.std.Console
import game.number.distributed.client.GameApp.HttpClientGuessGameWithFeedbackApp
import org.http4s.implicits.http4sLiteralsSyntax

object ClientApp extends IOApp.Simple {
  def program[F[_]: Async: Console]: F[Unit] = {
    // implicit val console: Console[F] = Console.make[F]

    Http.resource[F](uri"http://localhost:9001")
      .map { client => new HttpClientGuessGameWithFeedbackApp[F](client) }
      .use { app => app.run }
      .void
  }

  def run: IO[Unit] =
    program[IO]
}