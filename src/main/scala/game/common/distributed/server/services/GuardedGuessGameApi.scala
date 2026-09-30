package game.common.distributed.server.services

import cats.effect.MonadCancelThrow
import cats.effect.kernel.Ref
import cats.implicits.{catsSyntaxApplicativeErrorId, toFunctorOps}
import game.common.distributed.dto.GameId
import game.common.distributed.services.GuessGameApi
import game.common.distributed.utils.Monitor

import scala.util.control.NoStackTrace

object GuardedGuessGameApi {
  object Error {
    case object ConcurrentGuessRequest extends NoStackTrace
  }

  def make[F[_]: MonadCancelThrow: Ref.Make, S, G, R](
    guessGameApi: GuessGameApi[F, S, G, R]
  ): F[GuessGameApi[F, S, G, R]] =
    Monitor.make[F, GameId].map { monitor =>
      new GuessGameApi[F, S, G, R] {
        def startGame(settings: S): F[GameId] =
          guessGameApi.startGame(settings)

        def guess(gameId: GameId, guess: G): F[R] =
          monitor.tryEnter(gameId).use { acquired =>
            if (acquired) guessGameApi.guess(gameId, guess)
            else Error.ConcurrentGuessRequest.raiseError[F, R]
          }
      }
    }

  implicit class GuessGameApiOps[F[_], S, G, R](private val api: GuessGameApi[F, S, G, R]) extends AnyVal {
    def guarded(implicit F: MonadCancelThrow[F], RM: Ref.Make[F]): F[GuessGameApi[F, S, G, R]] =
      GuardedGuessGameApi.make[F, S, G, R](api)
  }
}