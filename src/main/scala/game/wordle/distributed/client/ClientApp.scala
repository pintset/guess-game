package game.wordle.distributed.client

import engine.service.core.GameSettings
import cats.effect._
import cats.implicits.{catsSyntaxApplicativeId, toFunctorOps}
import engine.core.domain.GuessResult
import engine.feedback.domain.GuessResultWithFeedback
import io.circe.{Decoder, Encoder}
import io.circe.generic.auto._

object ClientApp extends IOApp.Simple {
  // Логично, что клиент удаленный вообще почти ни от чего не зависит. Т.к. вся бизнес логика сидит на стороне сервера
  // Т.е. эта штука довольно универсальна, и технически может быть расширена вообще до чего угодно.
  // TODO: Тут хочется создать отдельный Remote Client хост, и ConsoleHost включить прямо в него.
  // Разницу здесь будет определять только GuessRemoteClient. Именно там будет скрыта Http реализация, Ws, или ещё какая-то другая.
//  def program[F[_]: Async: Console, S: Encoder, G: Encoder, R: Decoder: Show: GameStatus](settings: GameSettings[F, S], parser: GuessParser[G]): F[Unit] = {
//    Http.resource[F, S, G, R](uri"http://localhost:9001")
//      .map { client =>
//        val gameService = HttpClientGameService.make[F, S, G, R](client, settings)
//        ConsoleHost.make(gameService, parser)
//      }
//      .use { app => app.run }
//      .void
//  }

  def run: IO[Unit] = {
    // TODO Импорт ниже конфликтует с cats.implicits._
    // Меняем иморты Show
    import game.wordle.standalone.app.GameShowInstances._

    // И Меняем сеттинги
    val settings: GameSettings[IO, Unit] = new GameSettings[IO, Unit] {
      def getSettings: IO[Unit] = ().pure[IO]
    }

    game.number.distributed.client.ClientApp.program[IO, Unit, String, GuessResultWithFeedback[GuessResult[String], List[String]]](settings, identity)
  }
}
