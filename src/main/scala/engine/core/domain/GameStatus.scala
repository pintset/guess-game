package engine.core.domain

trait GameStatus[R] {
  def gameIsFinished(guessResult: R): Boolean
}