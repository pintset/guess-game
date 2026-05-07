package engine.feedback

import cats._
import cats.implicits._
import engine.core
import engine.service.core.{GamePlay, GameService, GameSettings, GameStatus, GameTerminal}
import engine.core.syntax._
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.feedback.GuessFeedbackGenerator

// TODO Cyclic reference
//trait GuessGameApp[F[_]] extends core.GuessGameApp[F] {
//  type GuessFeedback
//  override type GuessResult = GuessResultWithFeedback[super.GuessResult, GuessFeedback]
//
//
//
//  def guessFeedbackGenerator: GuessFeedbackGenerator[F, Guess, GuessFeedback]
//
//
//}
