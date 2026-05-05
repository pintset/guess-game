package engine.service.feedback

import cats._
import cats.implicits._
import cats.mtl.{Ask, Stateful}

trait GuessFeedbackProvider[F[_], A] {
  type Guess = A
  type Feedback

  def getLatestFeedback: F[Feedback]
  def setFeedback(guess: Guess): F[Unit]
}

object GuessFeedbackProvider {
  def make[F[_]: FlatMap: Stateful[*[_], GuessFeedback], Guess, GuessFeedback](
  // def make[F[_]: FlatMap: Stateful[*[_], GuessFeedback]: HasAnswer[*[_], Guess], Guess, GuessFeedback](
      answer: Guess, analyzer: GuessAnalyzer[Guess, GuessFeedback]): GuessFeedbackProvider[F, Guess] { type Feedback = GuessFeedback } = new GuessFeedbackProvider[F, Guess] {

    override type Feedback = GuessFeedback

    override def getLatestFeedback: F[Feedback] =
      Stateful[F, Feedback].get

    override def setFeedback(guess: Guess): F[Unit] =
      Stateful[F, Feedback].set(analyzer.analyze(guess, answer))
  }
}