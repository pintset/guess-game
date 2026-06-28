package game.number.distributed.client

import cats._
import cats.effect._
import cats.effect.implicits._
import cats.effect.std.Console
import cats.implicits.toFunctorOps
import engine.core.domain.GuessResult
import engine.feedback.domain.GuessResultWithFeedback
import game.number.standalone.app.Configuration.ConsoleGuessGameApp
import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
import game.number.standalone.service.NumberGameSettings
import org.http4s.implicits.http4sLiteralsSyntax
import io.circe.generic.auto._

object ClientApp extends IOApp.Simple {
  def program[F[_]: Async: Console]: F[Unit] = {
    // implicit val console: Console[F] = Console.make[F]

    Http.resource[F, GuessNumberGameSettings, Int, GuessResultWithFeedback[GuessResult[Int], Option[GuessNumberGameFeedback]]](uri"http://localhost:9001")
      .map { client =>
        val gameEngine = HttpClientGameEngine.make[F, GuessNumberGameSettings, Int, Option[GuessNumberGameFeedback]](client)
        // TODO Импорт ниже конфликтует с cats.implicits._
        import game.number.standalone.app.config.GameShowInstances._
        ConsoleGuessGameApp.make(NumberGameSettings.make, gameEngine, _.toInt)
      }
      .use { app => app.run }
      .void
  }

  def run: IO[Unit] =
    program[IO]
}