package game.wordle.services

import cats.effect.{Concurrent, Sync}
import cats.implicits.{catsSyntaxApplicativeErrorId, catsSyntaxMonadError, toFlatMapOps, toFunctorOps}
import fs2.io.file.Files
import game.common.distributed.dto.GameId
import game.common.distributed.server.GuessGameApiRoutes.ErrorResponse
import game.wordle.distributed.client.services.HttpClient
import game.wordle.distributed.dto.ValidationParamsRequest
import game.wordle.domain.ValidationParams
import io.circe.{Decoder, Encoder}
import io.circe.parser.decode
import org.http4s.client.dsl.Http4sClientDsl
import org.http4s.{InvalidMessageBodyFailure, Method, Request, Status, Uri}
import org.http4s.circe.CirceEntityCodec._
import org.http4s.implicits.http4sLiteralsSyntax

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
  // TODO Сам вот этот клиент c (Expect) нужно отделить
  // Можно попробовать даже сделать один
  def client[F[_]](client: HttpClient[F]): ValidationParamsService[F] = {
    val dsl = new Http4sClientDsl[F] {}
    import dsl._

    new ValidationParamsService[F] {
      private val gameId = GameId(UUID.randomUUID())

      def getSupportedLanguages: F[Set[String]] =
        client.expect[Set[String]](Method.GET(uri"languages"))

      def getValidationParams(language: String): F[ValidationParams] =
        client.expect[ValidationParams](Method.POST(ValidationParamsRequest(language, gameId), uri"guess" / "params"))
    }
  }
}