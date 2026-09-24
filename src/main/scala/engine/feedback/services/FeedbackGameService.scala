package engine.feedback.services

import cats.effect.kernel.Ref
import cats.{Eq, Monad}
import cats.implicits.catsSyntaxTuple2Semigroupal
import engine.core.domain.GameConfig
import engine.core.domain.result.GuessResult
import engine.core.services.GamePlay.GamePlayState
import engine.core.services.{GamePlay, GameSecretGenerator, GameService, GuessAnalyzer}
import engine.feedback.domain.result.GuessResultWithFeedback
import engine.core.services.GuessAnalyzer._

object FeedbackGameService {
  final class PartiallyApplied[F[_]](val dummy: Boolean = true) extends AnyVal {
    def apply[S: GameConfig, G: Eq, FB](
      secretGenerator: GameSecretGenerator[F, S, G],
      feedbackGuessAnalyzer: GuessAnalyzer[G, GamePlayState[G], FB]
    )(implicit F: Monad[F], RM: Ref.Make[F]): GameService[F, S, G, GuessResultWithFeedback[GuessResult[G], FB]] =
      GameService.make(
        secretGenerator,
        (GuessAnalyzer.default[G] _, feedbackGuessAnalyzer).mapN(GuessResultWithFeedback.apply),
        GamePlay.make[F, G, GuessResultWithFeedback[GuessResult[G], FB]]
      )
  }

  def make[F[_]] = new PartiallyApplied[F]
}