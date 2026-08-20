package game.number.standalone.model

import java.lang._
import cats.{MonadThrow, Order, Show}
import cats.data.ValidatedNec
import cats.implicits.{catsSyntaxTuple3Semigroupal, catsSyntaxTuple4Semigroupal, toBifunctorOps, toContravariantOps}
import cats.kernel.Eq
import cats.syntax.either._
import engine.service.core.GuessParser
import game.number.standalone.common.Validations

object domain {
  val allowedMinimum: Int = 0
  val allowedMaximum: Int = 100
  val minimumAllowedGap: Int = 50

//  sealed trait BusinessError extends Throwable
//  object BusinessError {
////    case class FailedToParseStringIntoByte(s: String) extends BusinessError
//    // case class GuessIsOutOfBounds(guess: Byte) extends BusinessError
//  }

  case class Guess private(value: Int) extends AnyVal
  object Guess {
//    implicit val guessOrder: Order[Guess] =
//      Order.from((x, y) => Byte.compare(x.value, y.value))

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

  object GuessParser {
    def make[F[_]: MonadThrow](guessNumberGameSettings: GuessNumberGameSettings): GuessParser[F, Guess] = s =>
      Guess
        .parse(s, guessNumberGameSettings)
        .leftMap(s => new IllegalArgumentException(s))
        .liftTo[F]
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

  // Это Feedback, но это конкретный фиксированный Feedback под конкретную игру. Остаётся здесь
  // Т.е. у engine.feedback пока что своего домена нет
  // Guess result feedback, report
  sealed abstract class GuessNumberGameFeedback
  object GuessNumberGameFeedback {
    case object Lower extends GuessNumberGameFeedback
    case object Greater extends GuessNumberGameFeedback
  }

  // final case class Guess(number: Int) extends AnyVal

  // final case class LiveGuess(value: Int) extends AnyVal
  // final case class Game[A](attemptsLeft: Int, guesses: List[A], answer: A)

//  // F[_] – это предполагаемый эффект. Его может не быть вообще
//  // A – это тип Guess, B – это тип GuessFeedback
//  trait GuessAnalyzer[A] {
//    type Feedback
//    def analyze(guess: A, answer: A): Feedback
//  }
//
//  object GuessAnalyzer {
//    // Это alias. Чтобы удобнее указать тип для имплисита intGuessAnalyzer
//    type Aux[A, R] = GuessAnalyzer[A] { type Feedback = R }
//
//    implicit val intGuessAnalyzer: Aux[Int, GuessFeedback] = new GuessAnalyzer[Int] {
//      override type Feedback = GuessFeedback
//
//      override def analyze(guess: Int, answer: Int): GuessFeedback =
//        if (answer < guess) GuessFeedback.Lower
//        else GuessFeedback.Greater
//    }
//  }

  // case class NextGuessData(nextGuess: Int)
}
