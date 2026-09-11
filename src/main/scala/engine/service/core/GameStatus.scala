package engine.service.core

trait GameStatus[R] {
  def gameIsFinished(guessResult: R): Boolean
}