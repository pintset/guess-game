package client.service

import cats._
import cats.implicits._
import cats.effect._
import cats.effect.implicits._
import cats.data.StateT
import cats.mtl.{Ask, Stateful}
import client.model.domain
import client.service.GamePlayService.HasAnswer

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
  def setFeedback(guess: Guess): F[Unit]
}

object GuessFeedbackProvider {
  def apply[F[_]: FlatMap: Stateful[*[_], GuessFeedback]: HasAnswer[*[_], Guess], Guess, GuessFeedback](analyzer: GuessAnalyzer[Guess, GuessFeedback]): GuessFeedbackProvider[F, Guess] { type Feedback = GuessFeedback } = new GuessFeedbackProvider[F, Guess] {
    override type Feedback = GuessFeedback

    override def getLatestFeedback: F[Feedback] =
      Stateful[F, Feedback].get

    override def setFeedback(guess: Guess): F[Unit] = {
      Ask.ask >>= { answer =>
        Stateful[F, Feedback].set(analyzer.analyze(guess, answer))
      }
    }
  }
}