package engine.service.feedback

import cats._
import cats.implicits._
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core.{GameContext, GamePlay, GamePlayBuilder}
import engine.service.feedback

object GamePlayBuilder {
  def make[F[_]: Monad, Guess, GuessResult, GFeedback](
      gamePlayBuilder: GamePlayBuilder[F, GameContext[Guess], Guess, GuessResult],
      feedbackProviderBuilder: Guess => GuessFeedbackGenerator[F, Guess] { type Feedback = GFeedback }): GamePlayBuilder[F, GameContext[Guess], Guess, GuessResultWithFeedback[GuessResult, GFeedback]] = new GamePlayBuilder[F, GameContext[Guess], Guess, GuessResultWithFeedback[GuessResult, GFeedback]] {
    override def buildGamePlay(gameContext: GameContext[Guess]): F[GamePlay[F, Guess, GuessResultWithFeedback[GuessResult, GFeedback]]] = {
      gamePlayBuilder.buildGamePlay(gameContext).map { gamePlay =>
        val feedbackProvider = feedbackProviderBuilder(gameContext.answer)
        feedback.GamePlay.make(gamePlay, feedbackProvider)
      }
    }
  }
}