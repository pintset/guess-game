package engine.service.core

import engine.core.domain.GameId

object GameSession {
  case class GameSessionState[+A](gameStates: Map[GameId, A]) {
    // TODO Реализовать обработку ошибок здесь
    // Здесь будет не Option, Здесь будет F который будет падать запрограммированной ошибкой
    def getGame(gameId: GameId): A =
      gameStates(gameId)

    // A = GamePlayState
    def updateGame[B >: A](gameId: GameId, gameState: B): GameSessionState[B] =
      GameSessionState(gameStates.updated(gameId, gameState))

    def removeGame[B >: A](gameId: GameId): GameSessionState[B] =
      GameSessionState(gameStates.removed(gameId))
  }

  object GameSessionState {
    def empty = GameSessionState(Map.empty)
  }
}