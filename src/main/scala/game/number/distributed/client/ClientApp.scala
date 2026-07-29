package game.number.distributed.client

import cats._
import cats.effect._
import cats.effect.std.Console
import cats.implicits.toFunctorOps
import engine.core.domain.GuessResult
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core
import engine.service.core.{GameService, GameSettings, GameStatus, GuessParser}
import game.number.{GuessGameProtocol, GuessNumberGame}
import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
import io.circe.{Decoder, Encoder}
import org.http4s.implicits.http4sLiteralsSyntax
import io.circe.generic.auto._

// Логично, что клиент удаленный вообще почти ни от чего не зависит. Т.к. вся бизнес логика сидит на стороне сервера
// Т.е. эта штука довольно универсальна, и технически может быть расширена вообще до чего угодно.
// TODO: Тут хочется создать отдельный Remote Client хост, и ConsoleHost включить прямо в него.
// Разницу здесь будет определять только GuessRemoteClient. Именно там будет скрыта Http реализация, Ws, или ещё какая-то другая.
object HttpClientGameService2 {
//  final class PartiallyApplied[F[_], P <: GuessGameProtocol](val dummy: Boolean = true) extends AnyVal {
//    def apply(implicit A: Async[F], sEnc: Encoder[P#Settings], gEnc: Encoder[P#Guess], rDec: Decoder[P#Result]): Resource[F, GameService[F, P#Settings, P#Guess, P#Result]] =
//      Http.resource[F, P#Settings, P#Guess, P#Result](uri"http://localhost:9001")
//        .map { client =>
//          HttpClientGameService.make[F, P#Settings, P#Guess, P#Result](client)
//        }
//  }
//
//  def make[F[_], P <: GuessGameProtocol] = new PartiallyApplied[F, P]

  def make[F[_]: Async, P <: GuessGameProtocol](implicit  sEnc: Encoder[P#Settings], gEnc: Encoder[P#Guess], rDec: Decoder[P#Result]): Resource[F, GameService[F, P#Settings, P#Guess, P#Result]] =
    Http.resource[F, P#Settings, P#Guess, P#Result](uri"http://localhost:9001")
      .map { client =>
        HttpClientGameService.make[F, P#Settings, P#Guess, P#Result](client)
      }
}

object ClientApp extends IOApp.Simple {
//  def program[F[_]: Async: Console, S: Encoder, G: Encoder, R: Decoder: Show: GameStatus](settings: GameSettings[F, S], parser: GuessParser[G]): F[Unit] = {
//    Http.resource[F, S, G, R](uri"http://localhost:9001")
//      .map { client =>
//        val gameService = HttpClientGameService.make[F, S, G, R](client, settings)
//        ConsoleHost.make(gameService, parser)
//      }
//      .use { app => app.run }
//      .void
//  }

  def run: IO[Unit] =
    GuessNumberGame.Console.httpApp[IO].use(_.run).void
}