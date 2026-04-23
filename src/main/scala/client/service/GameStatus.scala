package client.service

trait GameStatus[A] {
  def gameIsFinished(gameResult: A): Boolean
}