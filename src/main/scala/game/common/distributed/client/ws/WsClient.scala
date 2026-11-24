package game.common.distributed.client.ws

import cats.effect._
import cats.implicits.{catsSyntaxApplicativeError, toFunctorOps}
import cats.syntax.either._
import cats.syntax.flatMap._
import cats.MonadThrow
import game.common.distributed.client.common.RemoteClient
import game.common.distributed.codecs.circe._
import game.common.distributed.dto.ErrorResponseWithStatus
import io.circe.parser.decode
import io.circe.syntax.EncoderOps
import io.circe.{Decoder, Encoder}
import org.http4s.Status
import retry.Sleep

import java.net.ConnectException

trait WsClient[F[_]] {
  def expect[M: Encoder, R: Decoder](message: M): F[R]
}

object WsClient {
  def make[F[_]: Async](client: TextWsClient[F]): WsClient[F] =
    new WsClient[F] {
      def expect[M: Encoder, R: Decoder](message: M): F[R] =
        (for {
          _ <- client.send(message.asJson.toString)

          // Возможно нужно будет делать resend на стороне WSClient
          response <- client.receive.flatMap { input =>
            decode[R](input).left.map { decodeErr =>
              decode[ErrorResponseWithStatus](input)
                .fold(_ => RemoteClient.Error.UnsupportedServerResponse(Option(decodeErr.getMessage).getOrElse("")), errorResp =>
                  errorResp.statusCode match {
                    case Status.NotFound => RemoteClient.Error.ResourceNotFound
                    case _ => RemoteClient.Error.RequestServingFailed(s"${errorResp.statusCode}: ${errorResp.error}")
                  }
                )
            }.liftTo[F]
          }
        } yield response)
          .adaptErr {
            case ex: ConnectException =>
              RemoteClient.Error.ServerUnavailable(Option(ex.getMessage).getOrElse(""))
          }
    }

  implicit class WsClientOps[F[_]](private val wsClient: WsClient[F]) extends AnyVal {
    def withRetries(implicit M: MonadThrow[F], S: Sleep[F]): WsClient[F] =
      new WsClient[F] {
        def expect[M: Encoder, R: Decoder](message: M): F[R] =
          RemoteClient.Retry.request(wsClient.expect[M, R](message))
      }
  }
}