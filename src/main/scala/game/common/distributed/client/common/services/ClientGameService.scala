package game.common.distributed.client.common.services

import cats.effect.Concurrent
import cats.effect.implicits.genConcurrentOps_
import cats.implicits._
import engine.core.services.GameService
import game.common.distributed.services.GuessGameApi

object ClientGameService {
  def make[F[_]: Concurrent, S, G, R](client: GuessGameApi[F, S, G, R]): GameService[F, S, G, R] =
    settings =>
      client
        .startGame(settings)
        .memoize
        .map { gameIdF =>
          guess => gameIdF >>= { gameId => client.guess(gameId, guess) }
        }
}