package engine.core.services

trait GameStatus[R] {
  def gameIsFinished(guessResult: R): Boolean
}