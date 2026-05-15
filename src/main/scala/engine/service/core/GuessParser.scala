package engine.service.core

trait GuessParser[Guess] {
  def parse(value: String): Guess
}