package game.wordle.services

import cats.effect.Sync
import fs2.io.file.Files
import game.wordle.distributed.client.services.HttpClient
import org.http4s.Method
import org.http4s.client.dsl.Http4sClientDsl
import org.http4s.implicits.http4sLiteralsSyntax

trait SupportedLanguages[F[_]] {
  def getSupportedLanguages: F[Set[String]]
}

object SupportedLanguages {
  def server[F[_]: Sync: Files]: SupportedLanguages[F] =
    new SupportedLanguages[F] {
      def getSupportedLanguages: F[Set[String]] =
        Words.getSupportedLanguages(Words.filesPath)
    }

  // TODO with Http4sClientDsl?
  def client[F[_]](client: HttpClient[F]): SupportedLanguages[F] =
    new SupportedLanguages[F] {
      val dsl = new Http4sClientDsl[F] {}
      import dsl._

      def getSupportedLanguages: F[Set[String]] =
        client.expect[Set[String]](Method.GET(uri"languages"))
    }
}