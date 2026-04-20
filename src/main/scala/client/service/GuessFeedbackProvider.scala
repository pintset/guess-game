package client.service

import cats._
import cats.implicits._

import cats.effect._
import cats.effect.implicits._

import cats.data.StateT
import cats.mtl.Stateful
import client.model.domain.GuessFeedback

// В данном случае GuessFeedback – это конкретный тип
// Сделано специально
// Этот трейт — часть кастомной реализации, скажем.
trait GuessFeedbackProvider[F[_]] {
  def getLatestFeedback: F[GuessFeedback]
  def setFeedback(guessFeedback: GuessFeedback): F[Unit]
}

object GuessFeedbackProvider {
  def apply[F[_]](implicit F: Stateful[F, GuessFeedback]): GuessFeedbackProvider[F] = new GuessFeedbackProvider[F] {
    override def getLatestFeedback: F[GuessFeedback] =
      F.get

    override def setFeedback(guessFeedback: GuessFeedback): F[Unit] =
      F.set(guessFeedback)
  }

  type GuessFeedbackOp[F[_], A] = StateT[F, GuessFeedback, A]
}
