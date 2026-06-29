package game.number.distributed.client

import cats._
import cats.effect._
import cats.effect.std.Console
import cats.implicits.toFunctorOps
import engine.core.domain.GuessResult
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core.{GameSettings, GameStatus, GuessParser}
import game.number.standalone.app.Configuration.ConsoleHost
import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
import game.number.standalone.service.NumberGameSettings
import io.circe.{Decoder, Encoder}
import org.http4s.implicits.http4sLiteralsSyntax
import io.circe.generic.auto._

object ClientApp extends IOApp.Simple {
  // Логично, что клиент удаленный вообще почти ни от чего не зависит. Т.к. вся бизнес логика сидит на стороне сервера
  // Т.е. эта штука довольно универсальна, и технически может быть расширена вообще до чего угодно.
  // TODO: Тут хочется создать отдельный Remote Client хост, и ConsoleHost включить прямо в него.
  // Разницу здесь будет определять только GuessRemoteClient. Именно там будет скрыта Http реализация, Ws, или ещё какая-то другая.
  def program[F[_]: Async: Console, S: Encoder, G: Encoder, R: Decoder: Show: GameStatus](settings: GameSettings[F, S], parser: GuessParser[G]): F[Unit] = {
    Http.resource[F, S, G, R](uri"http://localhost:9001")
      .map { client =>
        val gameService = HttpClientGameService.make[F, S, G, R](client)
        ConsoleHost.make(settings, gameService, parser)
      }
      .use { app => app.run }
      .void
  }

  def run: IO[Unit] = {
    // TODO Импорт ниже конфликтует с cats.implicits._
    import game.number.standalone.app.config.GameShowInstances._
    program[IO, GuessNumberGameSettings, Int, GuessResultWithFeedback[GuessResult[Int], Option[GuessNumberGameFeedback]]](NumberGameSettings.make, _.toInt)
  }
}