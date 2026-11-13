package game.common.distributed.client.services

import cats.effect.Async
import cats.effect.kernel.{Concurrent, Resource}
import cats.implicits.{catsSyntaxApplicativeErrorId, catsSyntaxMonadError, toFlatMapOps}
import game.common.distributed.dto.ErrorResponse
import game.common.distributed.codecs.circe.errorResponseCodec
import io.circe.Decoder
import io.circe.parser.decode
import org.http4s.circe.CirceEntityCodec._
import org.http4s.ember.client.EmberClientBuilder
import org.http4s.{InvalidMessageBodyFailure, Request, Status, Uri}

import scala.util.control.NoStackTrace

trait HttpClient[F[_]] {
  def expect[R](request: Request[F])(implicit responseDecoder: Decoder[R]): F[R]
}

object HttpClient {
  sealed trait Error extends NoStackTrace

  object Error {
    case class ServerUnavailable(message: String) extends Error
    case class UnsupportedServerResponse(message: String) extends Error
    case class RequestServingFailed(serverResponse: String) extends Error
    case object ResourceNotFound extends Error
  }

  def make[F[_]: Concurrent](client: org.http4s.client.Client[F], host: Uri): HttpClient[F] =
    new HttpClient[F] {
      //    // Debug version
      //    def expect[Response: Decoder](request: Request[F]): F[Response] =
      //      client.run(request).use { response =>
      //        response.attemptAs[Response].rethrowT
      //      }

      // Add host to uri: request.withUri(host.resolve(request.uri))
      def expect[R: Decoder](request: Request[F]): F[R] =
        client.run(request.withUri(host.resolve(request.uri))).use { response =>
          if (response.status.isSuccess)
            response.as[R].adaptError {
              case failure: InvalidMessageBodyFailure =>
                Error.UnsupportedServerResponse(failure.message)
            }
          else if (response.status == Status.NotFound)
            Error.ResourceNotFound.raiseError[F, R]
          else {
            response.body
              .through(fs2.text.utf8.decode)
              .compile
              .string.flatMap { body =>
                val trimmedBody =
                  decode[ErrorResponse](body) match {
                    case Right(errorResponse) => errorResponse.error
                    case Left(_) => body.trim
                  }

                val message = if (trimmedBody.nonEmpty) s"; Message: $trimmedBody" else ""
                Error.RequestServingFailed(s"Status code: ${response.status.code}$message").raiseError[F, R]
              }
          }
        }.adaptError {
          case ex: java.net.ConnectException =>
            Error.ServerUnavailable(ex.getMessage)
        }
    }

  def mkEmberClient[F[_]: Async](uri: Uri): Resource[F, HttpClient[F]] =
    EmberClientBuilder.default[F].build
      // .map { org.http4s.client.middleware.Logger(logHeaders = false, logBody = true) }
      .map { client => HttpClient.make(client, uri) }
}