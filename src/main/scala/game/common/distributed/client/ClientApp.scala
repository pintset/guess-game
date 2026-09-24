package game.common.distributed.client

import cats.effect._
import engine.core.effects.Terminal
import engine.core.services.GameService
import game.common.distributed.client.HttpGuessGameApp.HttpGuessGameAppOps
import game.number.GuessNumberGame
import io.circe.{Decoder, Encoder}
import org.http4s.implicits.http4sLiteralsSyntax
// import io.circe.generic.auto._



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

  implicit val terminal: Terminal[IO] = Terminal.console[IO]

  def run: IO[Unit] =
    GuessNumberGame.Console.httpClientApp[IO].use(_.runWithRecovery).void
}