package engine.service.core

trait GameContextBuilder[F[_], A, B] {
  type Settings = A
  type Context = B

  def buildContext
}

// Программа
case class GameService[F[_]]() {

}
