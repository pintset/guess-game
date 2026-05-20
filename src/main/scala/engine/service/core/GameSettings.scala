package engine.service.core

trait GameSettings[F[_], GameSettings] {
  def getSettings: F[GameSettings]
}