package client.service

import cats._
import cats.implicits._
import cats.effect._
import cats.effect.implicits._
import cats.data.StateT
import cats.mtl.Stateful
import client.model.domain

// В данном случае GuessFeedback – это конкретный тип
// Сделано специально
// Этот трейт — часть кастомной реализации, скажем.
//trait GuessFeedbackProvider[F[_]] {
//  def getLatestFeedback: F[GuessFeedback]
//  def setFeedback(guessFeedback: GuessFeedback): F[Unit]
//}
//
//object GuessFeedbackProvider {
//  def apply[F[_]](implicit F: Stateful[F, GuessFeedback]): GuessFeedbackProvider[F] = new GuessFeedbackProvider[F] {
//    override def getLatestFeedback: F[GuessFeedback] =
//      F.get
//
//    override def setFeedback(guessFeedback: GuessFeedback): F[Unit] =
//      F.set(guessFeedback)
//  }
//
//  type GuessFeedbackOp[F[_], A] = StateT[F, GuessFeedback, A]
//}

// FeedbackProvider должен быть конкретным, с конкретным Guess
// Но попробуем это сделать потом
trait GuessFeedbackProvider[F[_], A] {
  type Guess = A
  type Feedback

  def getLatestFeedback: F[Feedback]
  def setFeedback(guess: Guess, answer: Guess): F[Unit]
}

object GuessFeedbackProvider {
  def apply[F[_], Guess, GuessFeedback](implicit F: Stateful[F, GuessFeedback], analyzer: GuessAnalyzer[Guess, GuessFeedback]): GuessFeedbackProvider[F, Guess] { type Feedback = GuessFeedback } = new GuessFeedbackProvider[F, Guess] {
    override type Feedback = GuessFeedback

    override def getLatestFeedback: F[Feedback] =
      F.get

    override def setFeedback(guess: Guess, answer: Guess): F[Unit] =
      F.set(analyzer.analyze(guess, answer))
  }

  // type GuessFeedbackOp[F[_], A] = StateT[F, GuessFeedback, A]
}