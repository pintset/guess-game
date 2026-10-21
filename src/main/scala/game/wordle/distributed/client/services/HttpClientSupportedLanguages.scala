package game.wordle.distributed.client.services

import game.common.distributed.client.services.HttpClient
import game.wordle.services.SupportedLanguages
import org.http4s.Method
import org.http4s.client.dsl.Http4sClientDsl
import org.http4s.implicits.http4sLiteralsSyntax

object HttpClientSupportedLanguages {
  def make[F[_]](client: HttpClient[F]): SupportedLanguages[F] =
    new SupportedLanguages[F] with Http4sClientDsl[F] {
      def getSupportedLanguages: F[Set[String]] =
        client.expect[Set[String]](Method.GET(uri"languages"))
    }
}