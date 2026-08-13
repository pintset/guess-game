package game.number.standalone.model

import java.lang._
import cats.{MonadThrow, Order, Show}
import cats.data.{NonEmptyChain, Validated}
import cats.implicits.{toBifunctorOps, toContravariantOps}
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

    def parse(s: String, guessNumberGameSettings: GuessNumberGameSettings): Either[String, Guess] = {
      for {
        number <- Validations.int(s)
        guess <- Either.cond(
          number >= guessNumberGameSettings.minNumber.value && number <= guessNumberGameSettings.maxNumber.value,
          Guess(number),
          s"Provided guess value $number is out of bounds: [${guessNumberGameSettings.minNumber.value}, ${guessNumberGameSettings.maxNumber.value}]"
        )
      } yield guess
    }

    def unsafeOf(i: Int): Guess = Guess(i)
  }

  object GuessParser {
    def make[F[_]: MonadThrow](guessNumberGameSettings: GuessNumberGameSettings): GuessParser[F, Guess] = s =>
      Guess
        .parse(s, guessNumberGameSettings)
        .leftMap(s => new IllegalArgumentException(s))
        .liftTo[F]
  }

  case class GuessNumberGameSettings private(minNumber: Guess, maxNumber: Guess, maxNumberOfAttempts: Int = 5)
  object GuessNumberGameSettings {
    val default = GuessNumberGameSettings(Guess.unsafeOf(0), Guess.unsafeOf(50))

//    def make(minNumber: Int, maxNumber: Int, maxNumberOfAttempts: Int = 5) = {
//      val defaultMin = 0
//      val defaultMax = 100
//      val minDistance = 50
//
//
//    }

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
