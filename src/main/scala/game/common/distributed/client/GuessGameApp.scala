package game.common.distributed.client

import cats.MonadThrow
import cats.effect.std.Console
import cats.implicits.catsSyntaxApplicativeError
import engine.core.GuessGameApp

object GuessGameApp {
  implicit class GuessGameAppOps[F[_], S, G, R](private val app: GuessGameApp[F, S, G, R]) extends AnyVal {
    def runWithRecovery(implicit F: MonadThrow[F], C: Console[F]): F[Unit] = {
      def formatError(ex: GuessGameApiError): String = ex match {
        case GuessGameApiError.ServerUnavailable(message) => s"Server connection error\n$message"
        case GuessGameApiError.UnsupportedServerResponse(message) => s"Unsupported server response\n$message"
        case GuessGameApiError.RequestServingFailed(message) => s"Server has failed to process request\n$message"
        case GuessGameApiError.GameNotFound => "Game is no longer available"
      }

      app.run.recoverWith {
        case err: GuessGameApiError => Console[F].println(formatError(err))
      }
    }
  }
}
