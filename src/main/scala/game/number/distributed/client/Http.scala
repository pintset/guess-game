package game.number.distributed.client

import cats.effect.{Async, Concurrent, Resource}
import io.circe.{Decoder, Encoder}
import org.http4s.client.dsl.Http4sClientDsl
import org.http4s.{Method, Request, Uri}
import cats.syntax.bifunctor._
import engine.core.domain
import engine.core.domain.GameId
import engine.feedback.domain.GuessResultWithFeedback
import game.number.distributed.server.Http.GuessRequest
import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
import io.circe.generic.auto._
import org.http4s.circe.CirceEntityCodec._
import org.http4s.ember.client.EmberClientBuilder

trait GuessGameHttpApiClient[F[_], Guess, GuessResult] {
  def startGame(settings: GuessNumberGameSettings): F[GameId]
  def guess(gameId: GameId, guess: Guess): F[GuessResult]
}

object Http {
  def make[F[_]: Concurrent](client: org.http4s.client.Client[F], host: Uri): GuessGameHttpApiClient[F, Int, GuessResultWithFeedback[domain.GuessResult[Int], GuessNumberGameFeedback]] = {
    val dsl = new Http4sClientDsl[F] {}
    import dsl._

//    def expect[R: Decoder](request: Request[F]): F[R] =
//      client.run(request).use { response =>
//        response.attemptAs[R].leftWiden[Throwable].leftSemiflatMap { failure =>
//          response.attemptAs[ErrorResponse]
//            .leftWiden[Throwable].fold(_ => failure, er => new Error(er.error))
//        }.rethrowT
//      }

    def expect[R: Decoder](request: Request[F]): F[R] =
      client.run(request).use { response =>
        response.attemptAs[R].rethrowT
      }

//          .leftWiden[Throwable].leftSemiflatMap { failure =>
//          response.attemptAs[ErrorResponse]
//            .leftWiden[Throwable].fold(_ => failure, er => new Error(er.error))
//        }.rethrowT
//      }

    new GuessGameHttpApiClient[F, Int, GuessResultWithFeedback[domain.GuessResult[Int], GuessNumberGameFeedback]] {
      def startGame(settings: GuessNumberGameSettings): F[GameId] =
        expect[GameId](Method.POST(settings, host / "start"))

      def guess(gameId: GameId, guess: Int): F[GuessResultWithFeedback[domain.GuessResult[Int], GuessNumberGameFeedback]] =
        expect[GuessResultWithFeedback[domain.GuessResult[Int], GuessNumberGameFeedback]](Method.POST(GuessRequest(gameId, guess), host / "guess"))
    }
  }

  def resource[F[_]: Async](host: Uri): Resource[F, GuessGameHttpApiClient[F, Int, GuessResultWithFeedback[domain.GuessResult[Int], GuessNumberGameFeedback]]] =
    EmberClientBuilder.default[F].build
      // .map { org.http4s.client.middleware.Logger(logHeaders = false, logBody = true) }
      .map { client => make(client, host) }
}