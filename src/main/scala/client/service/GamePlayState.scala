package client.service

// Looks like fold (zero + folder)
// It could be monoid, but it is not A op A => A
// It is S op A => S
trait GamePlayState[+A] {
  def initial: GamePlayState[A]
  def addGuess[B >: A](guess: B): GamePlayState[B]
}

// Серверная реализация
case class ServerGamePlayState[A](attemptsLeft: Int, guesses: List[A]) extends GamePlayState[A] {
  // TODO Recursive initial. Refactor
  override def initial: GamePlayState[A] = ServerGamePlayState.initial

  override def addGuess[B >: A](guess: B): GamePlayState[B] =
    // Number of attempts 5 - 1. Так проверка идет после первого хода
    // Т.е. получается что как минимум одна попытка сделать один ход всегда существует
    // Тут в итоге потребуются сеттинги
    copy(attemptsLeft = attemptsLeft - 1, guesses = guess :: guesses)
}

object ServerGamePlayState {
  def initial[A] = ServerGamePlayState[A](4, List.empty)
}

//object GamePlayState {
//  case class GamePlayStateData()
//
//  def make[F[_]] = new GamePlayState[Int] {
//    override def initial: GamePlayState[Int] =
//      GamePlayState()
//
//    override def addGuess(guess: Int): GamePlayState[Int] = ???
//  }
//}
