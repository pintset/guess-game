package game.common.distributed.client

import cats.MonadThrow
import cats.effect.std.Console
import cats.effect.{Async, Concurrent, Resource}
import cats.implicits.{catsSyntaxApplicativeError, catsSyntaxApplicativeErrorId, catsSyntaxMonadError, toFlatMapOps}
import engine.core.GuessGameApp
import game.common.distributed.GuessGameApi
import game.common.distributed.domain.{GameId, GuessRequest}
import game.common.distributed.server.Http.ErrorResponse
import io.circe.{Decoder, Encoder}
import org.http4s.circe.CirceEntityCodec._
import org.http4s.client.dsl.Http4sClientDsl
import org.http4s.ember.client.EmberClientBuilder
import org.http4s.{InvalidMessageBodyFailure, Method, Request, Status, Uri}
import game.common.distributed.codecs.gameIdCodec
import game.common.distributed.codecs.guessRequestEncoder

import scala.util.control.NoStackTrace

// TODO Поддумай над тем, как передавать общие кодеки. Может сделать так, чтобы они все были зависимостями
// Пример — GameId. Сделать его не через import выше, а через явный параметр. Потому что тогда у тебя получается фигня
// С другой стороны, у тебя вылезет лишнаяя зависимость. А GameId чисто внутренняя штука. А чисто внутренние штуки
// должны быть скрыты от пользователя и импортироваться отдельно, внутри этих штук. Там где клиенты создаются они
// торчать не должны, т.к. для изменения по сути не предусмотрены.

sealed trait GuessGameApiError extends NoStackTrace

object GuessGameApiError {
  case class ServerUnavailable(message: String) extends GuessGameApiError
  case class UnsupportedServerResponse(message: String) extends GuessGameApiError
  case class RequestServingFailed(serverResponse: String) extends GuessGameApiError
  case object GameNotFound extends GuessGameApiError
}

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

object ClientGuessGameApi {
  def make[F[_]: Concurrent, S: Encoder, G: Encoder, R: Decoder](client: org.http4s.client.Client[F], host: Uri): GuessGameApi[F, S, G, R] = {
    val dsl = new Http4sClientDsl[F] {}
    import dsl._

//    // Debug version
//    def expect[Response: Decoder](request: Request[F]): F[Response] =
//      client.run(request).use { response =>
//        response.attemptAs[Response].rethrowT
//      }

    def expect[Response: Decoder](request: Request[F]): F[Response] =
      client.run(request).use { response =>
        if (response.status.isSuccess)
          response.as[Response].adaptError {
            case failure: InvalidMessageBodyFailure =>
              GuessGameApiError.UnsupportedServerResponse(failure.message)
          }
        else if (response.status == Status.NotFound)
          GuessGameApiError.GameNotFound.raiseError[F, Response]
        else {
          response.body
            .through(fs2.text.utf8.decode)
            .compile
            .string.flatMap { body =>
              val trimmedBody =
                io.circe.parser.decode[ErrorResponse](body) match {
                  case Right(errorResponse) => errorResponse.error
                  case Left(_) => body.trim
                }

              val message = if (trimmedBody.nonEmpty) s"; Message: $trimmedBody" else ""
              GuessGameApiError.RequestServingFailed(s"Status code: ${response.status.code}$message").raiseError[F, Response]
            }
        }
      }.adaptError {
        case ex: java.net.ConnectException =>
          GuessGameApiError.ServerUnavailable(ex.getMessage)
      }

    new GuessGameApi[F, S, G, R] {
      def startGame(settings: S): F[GameId] =
        expect[GameId](Method.POST(settings, host / "start"))

      def guess(gameId: GameId, guess: G): F[R] =
        expect[R](Method.POST(GuessRequest(gameId.uuid, guess), host / "guess"))
    }
  }

  def resource[F[_]: Async, S: Encoder, G: Encoder, R: Decoder](host: Uri): Resource[F, GuessGameApi[F, S, G, R]] =
    EmberClientBuilder.default[F].build
      // .map { org.http4s.client.middleware.Logger(logHeaders = false, logBody = true) }
      .map { client => make(client, host) }
}
