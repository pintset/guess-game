package game.common.distributed.client.services

import cats.effect.Concurrent
import cats.implicits.{catsSyntaxApplicativeErrorId, catsSyntaxMonadError, toFlatMapOps}
import game.common.distributed.codecs.circe.{gameIdCodec, guessRequestEncoder}
import game.common.distributed.dto.{GameId, GuessRequest}
import game.common.distributed.server.GuessGameApiRoutes.ErrorResponse
import game.common.distributed.services.GuessGameApi
import io.circe.parser.decode
import io.circe.{Decoder, Encoder}
import org.http4s.circe.CirceEntityCodec._
import org.http4s.client.dsl.Http4sClientDsl
import org.http4s.{InvalidMessageBodyFailure, Method, Request, Status, Uri}

import scala.util.control.NoStackTrace

object ClientGuessGameApi {
  sealed trait Error extends NoStackTrace

  object Error {
    case class ServerUnavailable(message: String) extends Error
    case class UnsupportedServerResponse(message: String) extends Error
    case class RequestServingFailed(serverResponse: String) extends Error
    case object GameNotFound extends Error
  }

  // Concurrent is needed by Circe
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
              Error.UnsupportedServerResponse(failure.message)
          }
        else if (response.status == Status.NotFound)
          Error.GameNotFound.raiseError[F, Response]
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
              Error.RequestServingFailed(s"Status code: ${response.status.code}$message").raiseError[F, Response]
            }
        }
      }.adaptError {
        case ex: java.net.ConnectException =>
          Error.ServerUnavailable(ex.getMessage)
      }

    new GuessGameApi[F, S, G, R] {
      def startGame(settings: S): F[GameId] =
        expect[GameId](Method.POST(settings, host / "start"))

      def guess(gameId: GameId, guess: G): F[R] =
        expect[R](Method.POST(GuessRequest(gameId.uuid, guess), host / "guess"))
    }
  }
}