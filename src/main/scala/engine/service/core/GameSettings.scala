package engine.service.core

trait GameSettings[F[_], S] {
  def getSettings: F[S]
}