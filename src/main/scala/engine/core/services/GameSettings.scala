package engine.core.services

trait GameSettings[F[_], S] {
  def getSettings: F[S]
}