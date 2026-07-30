package game.number.distributed.client

import cats.effect.implicits.genConcurrentOps_
import cats.implicits._
import cats.effect.Concurrent
import engine.service.core.GameService

object RemoteGameService {
  def make[F[_]: Concurrent, S, G, R](client: GuessGameRemoteClient[F, S, G, R]): GameService[F, S, G, R] = settings =>
    client
      .startGame(settings)
      .memoize
      .map { gameIdF =>
        guess => gameIdF >>= { gameId => client.guess(gameId, guess) }
      }
}