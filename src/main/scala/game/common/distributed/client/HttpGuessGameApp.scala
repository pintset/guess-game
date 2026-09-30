package game.common.distributed.client

import cats.ApplicativeThrow
import cats.implicits.catsSyntaxApplicativeError
import engine.core.effects.Terminal
import engine.core.programs.GuessGame
import game.common.GameType.Http
import game.common.distributed.client.services.ClientGuessGameApi

object HttpGuessGameApp {
  implicit class HttpGuessGameAppOps[F[_], S, G, R](private val app: GuessGame[F, S, G, R] with Http) extends AnyVal {
    def runWithRecovery(implicit F: ApplicativeThrow[F], T: Terminal[F]): F[Unit] = {
      def formatError(ex: ClientGuessGameApi.Error): String = ex match {
        case ClientGuessGameApi.Error.ServerUnavailable(message) => s"Server connection error\n$message"
        case ClientGuessGameApi.Error.UnsupportedServerResponse(message) => s"Unsupported server response\n$message"
        case ClientGuessGameApi.Error.RequestServingFailed(message) => s"Server has failed to process request\n$message"
        case ClientGuessGameApi.Error.GameNotFound => "Game is no longer available"
      }

      app.run.recoverWith {
        case err: ClientGuessGameApi.Error => T.printLine(formatError(err))
      }
    }
  }
}