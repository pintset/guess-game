package engine.service.core

trait GuessParser[G] {
  def parse(value: String): G
}