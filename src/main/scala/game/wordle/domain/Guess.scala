package game.wordle.domain

import cats.implicits.{catsSyntaxFlatMapOps, toContravariantOps}
import cats.{Eq, Show}
import game.wordle.common.Validations

case class Guess private(value: String) extends AnyVal

object Guess {
  def make(params: ValidationParams, guess: String): Either[String, Guess] =
    Validations.hasLength(params.wordLength, guess) >>
      Validations.hasValidLetters(params.alphabet, guess) >>
        Validations.isSupportedWord(params.allowedWords, guess).map(Guess.unsafeOf)

  def unsafeOf(s: String): Guess = Guess(s)

  implicit val guessEq: Eq[Guess] = Eq.fromUniversalEquals
  implicit val guessShow: Show[Guess] = Show.catsShowForString.contramap(_.value)
}