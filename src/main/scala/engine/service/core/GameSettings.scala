package engine.service.core

trait GameSettings[F[_], A] {
  type GameSettings = A
  def getSettings: F[GameSettings]
}