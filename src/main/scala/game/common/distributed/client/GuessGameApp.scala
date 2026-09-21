package game.common.distributed.client

import cats.MonadThrow
import cats.effect.std.Console
import cats.implicits.catsSyntaxApplicativeError
import engine.core.programs.GuessGame

object GuessGameApp {
  implicit class GuessGameAppOps[F[_], S, G, R](private val app: GuessGame[F, S, G, R]) extends AnyVal {
    def runWithRecovery(implicit F: MonadThrow[F], C: Console[F]): F[Unit] = {
      def formatError(ex: ClientGuessGameApi.Error): String = ex match {
        case ClientGuessGameApi.Error.ServerUnavailable(message) => s"Server connection error\n$message"
        case ClientGuessGameApi.Error.UnsupportedServerResponse(message) => s"Unsupported server response\n$message"
        case ClientGuessGameApi.Error.RequestServingFailed(message) => s"Server has failed to process request\n$message"
        case ClientGuessGameApi.Error.GameNotFound => "Game is no longer available"
      }

      app.run.recoverWith {
        case err: ClientGuessGameApi.Error => Console[F].println(formatError(err))
      }
    }
  }
}
