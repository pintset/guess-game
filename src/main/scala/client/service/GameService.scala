package client.service

import cats.data._
import client.model.domain.GameId
import client.service.GamePlayService.GamePlayState
import client.service.GameService.GameServiceOp

trait GameService {
  val gameService: Service

  trait Service {
    def createGame(minNumber: Int, maxNumber: Int): GameServiceOp[GamePlayService]
  }
}

object GameService {
  case class GamesState(games: Map[GameId, GamePlayState]) {
    def getGame(gameId: GameId): Option[GamePlayState] =
      games.get(gameId)

    def updateGame(gameId: GameId, game: GamePlayState): GamesState =
      GamesState(games.updated(gameId, game))
  }

  type GameServiceOp[A] = State[GamePlayState, A]
}

trait LiveGameService extends GameService {
  val gameService = new Service {
    override def createGame(minNumber: Int, maxNumber: Int): GameServiceOp[GamePlayService] =
      State { gamesState =>
        // Тут будет ещё и IO. Потому что RND.
      }
  }
}
