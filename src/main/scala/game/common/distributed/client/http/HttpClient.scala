package game.common.distributed.client.http

import cats.MonadThrow
import cats.effect.kernel.Resource
import cats.effect.{Async, Temporal}
import cats.implicits.{catsSyntaxApplicativeErrorId, catsSyntaxMonadError, toFlatMapOps}
import game.common.distributed.client.common.RemoteClient
import game.common.distributed.codecs.circe.errorResponseCodec
import game.common.distributed.dto.ErrorResponse
import io.circe.Decoder
import io.circe.parser.decode
import org.http4s.circe.CirceEntityCodec._
import org.http4s.ember.client.EmberClientBuilder
import org.http4s.{InvalidMessageBodyFailure, Request, Status, Uri}
import retry._

import java.net.ConnectException

trait HttpClient[F[_]] {
  def expect[R](request: Request[F])(implicit responseDecoder: Decoder[R]): F[R]
}

object HttpClient {
  def make[F[_]: Temporal](client: org.http4s.client.Client[F], host: Uri): HttpClient[F] =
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
                RemoteClient.Error.UnsupportedServerResponse(failure.message)
            }
          else if (response.status == Status.NotFound)
            RemoteClient.Error.ResourceNotFound.raiseError[F, R]
          else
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
                RemoteClient.Error.RequestServingFailed(s"Status code: ${response.status.code}$message").raiseError[F, R]
              }
        }.adaptError {
          case ex: ConnectException =>
            RemoteClient.Error.ServerUnavailable(Option(ex.getMessage).getOrElse(""))
        }
    }

  implicit class HttpClientOps[F[_]](private val httpClient: HttpClient[F]) extends AnyVal {
    def withRetries(implicit M: MonadThrow[F], S: Sleep[F]): HttpClient[F] =
      new HttpClient[F] {
        def expect[R](request: Request[F])(implicit responseDecoder: Decoder[R]): F[R] =
          RemoteClient.Retry.request(httpClient.expect[R](request))
      }
  }

  def mkEmberClient[F[_]: Async](uri: Uri): Resource[F, HttpClient[F]] =
    EmberClientBuilder.default[F].build
      // .map { org.http4s.client.middleware.Logger(logHeaders = false, logBody = true) }
      .map { client => HttpClient.make(client, uri).withRetries }
}