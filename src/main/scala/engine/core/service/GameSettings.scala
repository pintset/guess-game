package engine.core.service

trait GameSettings[F[_], S] {
  def getSettings: F[S]
}