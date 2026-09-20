package game.common.distributed.services

import game.common.distributed.domain.GameId

trait GuessGameApi[F[_], S, G, R] {
  def startGame(settings: S): F[GameId]
  def guess(gameId: GameId, guess: G): F[R]
}
