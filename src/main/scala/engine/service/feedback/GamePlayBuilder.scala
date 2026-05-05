package engine.service.feedback

import cats._
import cats.implicits._
import engine.service.core.{GameContext, GamePlay, GamePlayBuilder}
import engine.service.feedback

object GamePlayBuilder {
  def make[F[_]: Monad, Guess](
      gamePlayBuilder: GamePlayBuilder[F, GameContext[Guess], Guess],
      feedbackProviderBuilder: Guess => GuessFeedbackProvider[F, Guess]): GamePlayBuilder[F, GameContext[Guess], Guess] = new GamePlayBuilder[F, GameContext[Guess], Guess] {
    override def buildGamePlay(gameContext: Context): F[GamePlay[F, Guess]] = {
      gamePlayBuilder.buildGamePlay(gameContext).map { gamePlay =>
        val feedbackProvider = feedbackProviderBuilder(gameContext.answer)
        feedback.GamePlay.make(gamePlay, feedbackProvider)
      }
    }
  }
}