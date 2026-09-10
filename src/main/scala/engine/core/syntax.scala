package engine.core

import engine.service.core.GameStatus

object syntax {
  implicit class GuessResultOps[GuessResult](private val guessResult: GuessResult) extends AnyVal {
    def gameIsFinished(implicit gameStatus: GameStatus[GuessResult]): Boolean =
      gameStatus.gameIsFinished(guessResult)
  }
}