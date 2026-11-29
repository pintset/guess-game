package game.number.domain

import cats.Show
import cats.implicits.toContravariantOps
import cats.kernel.Eq
import game.number.common.Validations

case class Guess private(value: Int) extends AnyVal

object Guess {
  def make(numberGameSettings: NumberGameSettings, guess: Int): Either[String, Guess] =
    Validations.intIsInsideBounds(
      numberGameSettings.minNumber.value,
      numberGameSettings.maxNumber.value
    )(guess).map(Guess.unsafeOf)

  def parse(s: String, numberGameSettings: NumberGameSettings): Either[String, Guess] =
    for {
      number <- Validations.int(s)
      guess  <- make(numberGameSettings, number)
    } yield guess

  def unsafeOf(i: Int): Guess = Guess(i)

  implicit val guessEq: Eq[Guess] = Eq.fromUniversalEquals
  implicit val guessShow: Show[Guess] = Show.catsShowForInt.contramap(_.value)
}