package game.wordle.distributed.client.services

import game.common.distributed.client.services.HttpClient
import game.wordle.distributed.dto.WordPropertiesRequest
import game.wordle.domain.WordProperties
import game.wordle.services.WordPropertiesService
import org.http4s.Method
import org.http4s.client.dsl.Http4sClientDsl
import org.http4s.circe.CirceEntityCodec._
import org.http4s.implicits.http4sLiteralsSyntax

object HttpClientWordPropertiesService {
  def make[F[_]](client: HttpClient[F]): WordPropertiesService[F] = {
    new WordPropertiesService[F] with Http4sClientDsl[F] {
      def getWordProperties(language: String): F[WordProperties] =
        client.expect[WordProperties](Method.POST(WordPropertiesRequest(language), uri"guess" / "params"))
    }
  }
}