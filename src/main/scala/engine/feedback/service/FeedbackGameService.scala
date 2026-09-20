package engine.feedback.service

import cats.Eq
import cats.effect.Concurrent
import cats.implicits.catsSyntaxTuple2Semigroupal
import engine.core.domain.GuessResult
import engine.core.service.GamePlay.GamePlayState
import engine.core.service.{DefaultGamePlay, GameConfig, GameSecretGenerator, GameService, GuessAnalyzer}
import engine.feedback.domain.GuessResultWithFeedback

object FeedbackGameService {
  final class PartiallyApplied[F[_]](val dummy: Boolean = true) extends AnyVal {
    def apply[S: GameConfig, G: Eq, FB](
      secretGenerator: GameSecretGenerator[F, S, G],
      feedbackGuessAnalyzer: GuessAnalyzer[G, GamePlayState[G], FB]
    )(implicit C: Concurrent[F]): GameService[F, S, G, GuessResultWithFeedback[GuessResult[G], FB]] = {
      engine.core.service.GameService.make(
        secretGenerator,
        (GuessAnalyzer.make[G], feedbackGuessAnalyzer).mapN(GuessResultWithFeedback.apply),
        DefaultGamePlay.make[F, G, GuessResultWithFeedback[GuessResult[G], FB]]
      )
    }
  }

  def make[F[_]] = new PartiallyApplied[F]
}
