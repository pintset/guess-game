package game.number.distributed.client

import cats.effect.{Async, Concurrent, Resource}
import io.circe.{Decoder, Encoder}
import org.http4s.client.dsl.Http4sClientDsl
import org.http4s.{Method, Request, Uri}
import engine.core.domain.GameId
import game.number.distributed.server.Http.GuessRequest
import io.circe.generic.auto._
import game.number.distributed.codecs._
import org.http4s.circe.CirceEntityCodec._
import org.http4s.ember.client.EmberClientBuilder

trait GuessGameApi[F[_], S, G, R] {
  def startGame(settings: S): F[GameId]
  def guess(gameId: GameId, guess: G): F[R]
}

object ClientGuessGameApi {
  def make[F[_]: Concurrent, S: Encoder, G: Encoder, R: Decoder](client: org.http4s.client.Client[F], host: Uri): GuessGameApi[F, S, G, R] = {
    val dsl = new Http4sClientDsl[F] {}
    import dsl._

//    def expect[R: Decoder](request: Request[F]): F[R] =
//      client.run(request).use { response =>
//        response.attemptAs[R].leftWiden[Throwable].leftSemiflatMap { failure =>
//          response.attemptAs[ErrorResponse]
//            .leftWiden[Throwable].fold(_ => failure, er => new Error(er.error))
//        }.rethrowT
//      }

    def expect[Response: Decoder](request: Request[F]): F[Response] =
      client.run(request).use { response =>
        response.attemptAs[Response].rethrowT
      }

//          .leftWiden[Throwable].leftSemiflatMap { failure =>
//          response.attemptAs[ErrorResponse]
//            .leftWiden[Throwable].fold(_ => failure, er => new Error(er.error))
//        }.rethrowT
//      }

    new GuessGameApi[F, S, G, R] {
      def startGame(settings: S): F[GameId] =
        expect[GameId](Method.POST(settings, host / "start"))

      def guess(gameId: GameId, guess: G): F[R] =
        expect[R](Method.POST(GuessRequest(gameId, guess), host / "guess"))
    }
  }

  def resource[F[_]: Async, S: Encoder, G: Encoder, R: Decoder](host: Uri): Resource[F, GuessGameApi[F, S, G, R]] =
    EmberClientBuilder.default[F].build
      // .map { org.http4s.client.middleware.Logger(logHeaders = false, logBody = true) }
      .map { client => make(client, host) }
}
