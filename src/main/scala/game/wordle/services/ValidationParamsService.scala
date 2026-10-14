package game.wordle.services

import cats.effect.{Concurrent, Sync}
import cats.implicits.{catsSyntaxApplicativeErrorId, catsSyntaxMonadError, toFlatMapOps, toFunctorOps}
import fs2.io.file.Files
import game.common.distributed.dto.GameId
import game.common.distributed.server.GuessGameApiRoutes.ErrorResponse
import game.wordle.distributed.dto.ValidationParamsRequest
import game.wordle.domain.ValidationParams
import io.circe.{Decoder, Encoder}
import io.circe.parser.decode
import org.http4s.client.dsl.Http4sClientDsl
import org.http4s.{InvalidMessageBodyFailure, Method, Request, Status, Uri}
import org.http4s.circe.CirceEntityCodec._

import java.util.UUID
import scala.util.control.NoStackTrace


trait ValidationParamsService[F[_]] {
  def getSupportedLanguages: F[Set[String]]
  def getValidationParams(language: String): F[ValidationParams]
}

object ValidationParamsService {
  def server[F[_]: Sync: Files]: ValidationParamsService[F] = new ValidationParamsService[F] {
    def getSupportedLanguages: F[Set[String]] =
      Words.getSupportedLanguages(Words.filesPath)

    def getValidationParams(language: String): F[ValidationParams] =
      Words.load(language)
        .map { words =>
          ValidationParams(
            words.length,
            words.alphabet,
            words.validWords.toSet
          )
        }
  }

  sealed trait Error extends NoStackTrace

  object Error {
    case class ServerUnavailable(message: String) extends Error
    case class UnsupportedServerResponse(message: String) extends Error
    case class RequestServingFailed(serverResponse: String) extends Error
  }

  // Concurrent is needed by Circe
  def client[F[_]: Concurrent](client: org.http4s.client.Client[F], host: Uri): ValidationParamsService[F] = {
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

    new ValidationParamsService[F] {
      private val gameId = GameId(UUID.randomUUID())

      def getSupportedLanguages: F[Set[String]] =
        expect[Set[String]](Method.GET(host / "languages"))

      def getValidationParams(language: String): F[ValidationParams] =
        expect[ValidationParams](Method.POST(ValidationParamsRequest(language, gameId), host / "guess" / "params"))
    }
  }
}