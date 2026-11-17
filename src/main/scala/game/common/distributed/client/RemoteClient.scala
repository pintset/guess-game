package game.common.distributed.client

import cats.ApplicativeThrow
import cats.effect.{MonadCancelThrow, Resource}
import cats.implicits.catsSyntaxApplicativeError
import engine.core.effects.Terminal
import engine.core.programs.GuessGame
import game.common.GameType.Remote

import scala.util.control.NoStackTrace

object RemoteClient {
  sealed trait Error extends NoStackTrace
  object Error {
    case class ServerUnavailable(message: String) extends Error
    case class UnsupportedServerResponse(message: String) extends Error
    case class RequestServingFailed(serverResponse: String) extends Error
    case object ResourceNotFound extends Error
  }

  private def formatError(ex: Error): String = ex match {
    case Error.ServerUnavailable(message) => s"Server connection error\n$message"
    case Error.UnsupportedServerResponse(message) => s"Unsupported server response\n$message"
    case Error.RequestServingFailed(message) => s"Server has failed to process request\n$message"
    case Error.ResourceNotFound => "Game is no longer available"
  }

  implicit class RemoteGuessGameAppOps[F[_], S, G, R](private val app: GuessGame[F, S, G, R] with Remote) extends AnyVal {
    def runWithRecovery(implicit F: ApplicativeThrow[F], T: Terminal[F]): F[Unit] =
      app.run.recoverWith {
        case err: Error => T.printLine(formatError(err))
      }
  }

  implicit class RemoteGuessGameAppResourceOps[F[_], S, G, R](private val appResource: Resource[F, GuessGame[F, S, G, R] with Remote]) extends AnyVal {
    def runWithRecovery(implicit F: MonadCancelThrow[F], T: Terminal[F]): F[Unit] =
      appResource
        .use(_.run)
        .recoverWith {
          case err: Error => T.printLine(formatError(err))
        }
  }
}