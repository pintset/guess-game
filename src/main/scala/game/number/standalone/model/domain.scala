package game.number.standalone.model

import cats.Show
import cats.data.ValidatedNec
import cats.implicits.{catsSyntaxTuple4Semigroupal, toContravariantOps}
import cats.kernel.Eq
import cats.syntax.either._
import game.number.standalone.common.Validations

object domain {
  case class Guess private(value: Int) extends AnyVal
  object Guess {
    implicit val guessEq: Eq[Guess] = Eq.fromUniversalEquals
    implicit val guessShow: Show[Guess] = Show.catsShowForInt.contramap(_.value)

    def make(guessNumberGameSettings: GuessNumberGameSettings, guess: Int): Either[String, Guess] =
      Validations.intIsInsideBounds(guessNumberGameSettings.minNumber.value, guessNumberGameSettings.maxNumber.value)(guess).map(Guess.unsafeOf)

    def parse(s: String, guessNumberGameSettings: GuessNumberGameSettings): Either[String, Guess] =
      for {
        number <- Validations.int(s)
        guess <- make(guessNumberGameSettings, number)
      } yield guess

    def unsafeOf(i: Int): Guess = Guess(i)
  }

  case class GuessNumberGameSettings private(minNumber: Guess, maxNumber: Guess, maxNumberOfAttempts: Int)
  object GuessNumberGameSettings {
    val DefaultMin = 0
    val DefaultMax = 100
    val MinDistance = 50
    val MaxNumberOfAttempts = 5

    def unsafe(minNumber: Int, maxNumber: Int, maxNumberOfAttempts: Int = MaxNumberOfAttempts): GuessNumberGameSettings =
      GuessNumberGameSettings(Guess.unsafeOf(minNumber), Guess.unsafeOf(maxNumber), maxNumberOfAttempts)

    val default: GuessNumberGameSettings = GuessNumberGameSettings.unsafe(DefaultMin, DefaultMax, MaxNumberOfAttempts)

    def make(minNumber: Int, maxNumber: Int, maxNumberOfAttempts: Int = MaxNumberOfAttempts): ValidatedNec[String, GuessNumberGameSettings] = {
      val boundsTest = Validations.intIsInsideBounds(DefaultMin, DefaultMax) _
      (boundsTest(minNumber).toValidatedNec,
        boundsTest(maxNumber).toValidatedNec,
        Validations.intsAreOrdered(minNumber, maxNumber).toValidatedNec,
        Validations.enoughDistance(minNumber, maxNumber, MinDistance).toValidatedNec,
      ).mapN { (minNumber, maxNumber, _, _) =>
        GuessNumberGameSettings.unsafe(minNumber, maxNumber, maxNumberOfAttempts)
      }
    }
  }

  sealed abstract class GuessNumberGameFeedback
  object GuessNumberGameFeedback {
    case object Lower extends GuessNumberGameFeedback
    case object Greater extends GuessNumberGameFeedback
  }
}
