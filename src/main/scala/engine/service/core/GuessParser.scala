package engine.service.core

trait GuessParser[F[_], G] {
  def parse(s: String): F[G]
}