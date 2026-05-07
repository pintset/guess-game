package engine.service.feedback

import cats._
import cats.implicits._

trait GuessFeedbackGenerator[F[_], Guess, Feedback] {
  def generateFeedback(guess: Guess): F[Feedback]
}

object GuessFeedbackGenerator {
  def make[F[_]: Applicative, Guess, GuessFeedback](
      answer: Guess, analyzer: GuessAnalyzer[Guess, GuessFeedback]): GuessFeedbackGenerator[F, Guess, GuessFeedback] = new GuessFeedbackGenerator[F, Guess, GuessFeedback] {

    override def generateFeedback(guess: Guess): F[GuessFeedback] =
      analyzer.analyze(guess, answer).pure[F]
  }
}