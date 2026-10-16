package game.wordle.services

import cats.effect.Sync
import cats.implicits.toFunctorOps
import fs2.io.file.Files
import game.common.distributed.dto.GameId
import game.wordle.distributed.client.services.HttpClient
import game.wordle.distributed.dto.ValidationParamsRequest
import game.wordle.domain.ValidationParams
import org.http4s.client.dsl.Http4sClientDsl
import org.http4s.Method
import org.http4s.circe.CirceEntityCodec._
import org.http4s.implicits.http4sLiteralsSyntax

import java.util.UUID

trait ValidationParamsService[F[_]] {
  def getValidationParams(language: String): F[ValidationParams]
}

object ValidationParamsService {
  def server[F[_]: Sync: Files]: ValidationParamsService[F] = new ValidationParamsService[F] {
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

  // Concurrent is needed by Circe
  // TODO Сам вот этот клиент c (Expect) нужно отделить
  // Можно попробовать даже сделать один
  def client[F[_]](client: HttpClient[F]): ValidationParamsService[F] = {
    val dsl = new Http4sClientDsl[F] {}
    import dsl._

    new ValidationParamsService[F] {
      // TODO
      private val gameId = GameId(UUID.randomUUID())

      def getValidationParams(language: String): F[ValidationParams] =
        client.expect[ValidationParams](Method.POST(ValidationParamsRequest(language, gameId), uri"guess" / "params"))
    }
  }
}