package engine.core.services

trait GuessParser[F[_], G] {
  def parse(s: String): F[G]
}