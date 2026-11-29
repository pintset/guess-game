package engine.core.services

trait GameSecretGenerator[F[_], S, G] {
  def generateSecret(settings: S): F[G]
}