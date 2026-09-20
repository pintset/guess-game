package engine.core.service

trait GuessParser[F[_], G] {
  def parse(s: String): F[G]
}