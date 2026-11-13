package game.common.distributed.client

import cats.ApplicativeThrow
import cats.effect.{MonadCancel, MonadCancelThrow, Resource}
import cats.implicits.catsSyntaxApplicativeError
import engine.core.effects.Terminal
import engine.core.programs.GuessGame
import game.common.GameType.Http
import game.common.distributed.client.services.{HttpClient, HttpClientGuessGameApi}

// TODO Везде где идёт работа с клиентом, по идее нужно прикрутить эту обработку с ошибками. Только возможно
// с другими сообщениями.
object HttpGuessGameApp {
  implicit class HttpGuessGameAppOps[F[_], S, G, R](private val app: GuessGame[F, S, G, R] with Http) extends AnyVal {
    def runWithRecovery(implicit F: ApplicativeThrow[F], T: Terminal[F]): F[Unit] = {
      def formatError(ex: HttpClient.Error): String = ex match {
        case HttpClient.Error.ServerUnavailable(message) => s"Server connection error\n$message"
        case HttpClient.Error.UnsupportedServerResponse(message) => s"Unsupported server response\n$message"
        case HttpClient.Error.RequestServingFailed(message) => s"Server has failed to process request\n$message"
        case HttpClient.Error.ResourceNotFound => "Game is no longer available"
      }

      app.run.recoverWith {
        case err: HttpClient.Error => T.printLine(formatError(err))
      }
    }
  }

  implicit class HttpGuessGameAppResourceOps[F[_], S, G, R](private val appResource: Resource[F, GuessGame[F, S, G, R] with Http]) extends AnyVal {
    def runWithRecovery(implicit F: MonadCancelThrow[F], T: Terminal[F]): F[Unit] = {
      def formatError(ex: HttpClient.Error): String = ex match {
        case HttpClient.Error.ServerUnavailable(message) => s"Server connection error\n$message"
        case HttpClient.Error.UnsupportedServerResponse(message) => s"Unsupported server response\n$message"
        case HttpClient.Error.RequestServingFailed(message) => s"Server has failed to process request\n$message"
        case HttpClient.Error.ResourceNotFound => "Game is no longer available"
      }

      appResource
        .use(_.run)
        .recoverWith {
          case err: HttpClient.Error => T.printLine(formatError(err))
        }
    }
  }
}