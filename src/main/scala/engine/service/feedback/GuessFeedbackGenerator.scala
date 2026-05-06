package engine.service.feedback

import cats._
import cats.implicits._

trait GuessFeedbackGenerator[F[_], A] {
  // type Guess = A
  type Feedback

  def generateFeedback(guess: A): F[Feedback]
}

object GuessFeedbackGenerator {
  def make[F[_]: Applicative, Guess, GuessFeedback](
      answer: Guess, analyzer: GuessAnalyzer[Guess, GuessFeedback]): GuessFeedbackGenerator[F, Guess] { type Feedback = GuessFeedback } = new GuessFeedbackGenerator[F, Guess] {

    override type Feedback = GuessFeedback

    override def generateFeedback(guess: Guess): F[GuessFeedback] =
      analyzer.analyze(guess, answer).pure[F]
  }
}