package engine.service.feedback

import cats._
import cats.implicits._

//trait GuessFeedbackGenerator[F[_], Guess, R, Feedback] {
//  def generateFeedback(guess: Guess, guessResult: R): F[Option[Feedback]]
//}
//
//object GuessFeedbackGenerator {
//  def make[F[_]: Applicative, Guess, R, GuessFeedback](
//      answer: Guess, analyzer: GuessAnalyzer[Guess, R, GuessFeedback]): GuessFeedbackGenerator[F, Guess, R, GuessFeedback] = new GuessFeedbackGenerator[F, Guess, R, GuessFeedback] {
//
//    override def generateFeedback(guess: Guess, guessResult: R): F[Option[GuessFeedback]] =
//      analyzer.analyze(guess, answer, guessResult).pure[F]
//  }
//}