package game.number.domain

import cats.data.ValidatedNec
import cats.implicits.catsSyntaxTuple4Semigroupal
import cats.syntax.either._
import game.number.common.Validations

case class NumberGameSettings private(
  minNumber: Guess,
  maxNumber: Guess,
  maxNumberOfAttempts: Int
)

object NumberGameSettings {
  val DefaultMin          = 0
  val DefaultMax          = 100
  val MinDistance         = 50
  val MaxNumberOfAttempts = 5

  def unsafe(
    minNumber: Int,
    maxNumber: Int,
    maxNumberOfAttempts: Int = MaxNumberOfAttempts
  ): NumberGameSettings =
    NumberGameSettings(
      Guess.unsafeOf(minNumber),
      Guess.unsafeOf(maxNumber),
      maxNumberOfAttempts
    )

  val default: NumberGameSettings =
    NumberGameSettings.unsafe(DefaultMin, DefaultMax, MaxNumberOfAttempts)

  def make(
    minNumber: Int,
    maxNumber: Int,
    maxNumberOfAttempts: Int = MaxNumberOfAttempts
  ): ValidatedNec[String, NumberGameSettings] = {
    val boundsTest = Validations.intIsInsideBounds(DefaultMin, DefaultMax) _

    (boundsTest(minNumber).toValidatedNec,
      boundsTest(maxNumber).toValidatedNec,
      Validations.intsAreOrdered(minNumber, maxNumber).toValidatedNec,
      Validations.enoughDistance(minNumber, maxNumber, MinDistance).toValidatedNec,
    ).mapN { (minNumber, maxNumber, _, _) =>
      NumberGameSettings.unsafe(minNumber, maxNumber, maxNumberOfAttempts)
    }
  }
}