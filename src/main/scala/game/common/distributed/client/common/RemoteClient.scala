package game.common.distributed.client.common

import cats.effect.{MonadCancelThrow, Resource}
import cats.implicits.{catsSyntaxApplicativeError, catsSyntaxSemigroup}
import cats.{Applicative, ApplicativeThrow, MonadThrow}
import engine.core.effects.Terminal
import engine.core.programs.GuessGame
import game.common.GameType.Remote
import retry.{RetryPolicies, RetryPolicy, Sleep, retryingOnSomeErrors}

import scala.concurrent.duration.DurationInt
import scala.util.control.NoStackTrace

object RemoteClient {
  sealed trait Error extends NoStackTrace
  object Error {
    case class ServerUnavailable(message: String) extends Error
    case class UnsupportedServerResponse(message: String) extends Error
    case class RequestServingFailed(serverResponse: String) extends Error
    case object ResourceNotFound extends Error
  }

  object Retry {
    def policy[F[_] : Applicative]: RetryPolicy[F] =
      RetryPolicies.limitRetries[F](3) |+| RetryPolicies.exponentialBackoff[F](1.second)

    def isTransientError[F[_]: Applicative](err: Throwable): F[Boolean] =
      Applicative[F].pure {
        err match {
          case _: Error.ResourceNotFound.type => false
          case _: Error.UnsupportedServerResponse => false
          case _ => true
        }
      }

    def request[F[_]: MonadThrow: Sleep, A](fa: F[A]): F[A] =
      retryingOnSomeErrors[A][F, Throwable](
        policy,
        isTransientError[F],
        (_, _) => Applicative[F].unit
      )(fa)
  }

  private def skipEmptyMessage(message: String): String =
    if (message == "") ""
    else "\n" + message

  private def formatError(ex: Error): String = ex match {
    case Error.ServerUnavailable(message) => s"Server connection error${skipEmptyMessage(message)}"
    case Error.UnsupportedServerResponse(message) => s"Unsupported server response${skipEmptyMessage(message)}"
    case Error.RequestServingFailed(message) => s"Server has failed to process request${skipEmptyMessage(message)}"
    case Error.ResourceNotFound => "Game is no longer available"
  }

  implicit class RemoteGuessGameAppOps[F[_], S, G, R](private val app: GuessGame[F, S, G, R] with Remote) extends AnyVal {
    def runWithRecovery(implicit F: ApplicativeThrow[F], T: Terminal[F]): F[Unit] =
      app.run.recoverWith {
        case err: Error => T.printLine(formatError(err))
      }
  }

  implicit class RemoteGuessGameAppResourceOps[F[_], S, G, R](private val appResource: Resource[F, GuessGame[F, S, G, R] with Remote]) extends AnyVal {
    def runWithRecovery(implicit F: MonadCancelThrow[F], T: Terminal[F]): Resource[F, Unit] =
      appResource
        .evalMap(_.run)
        .recoverWith {
          case err: Error => Resource.eval(T.printLine(formatError(err)))
        }
  }
}