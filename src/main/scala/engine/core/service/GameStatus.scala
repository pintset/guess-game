package engine.core.service

trait GameStatus[R] {
  def gameIsFinished(guessResult: R): Boolean
}