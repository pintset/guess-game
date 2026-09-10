package engine.service.feedback

import cats.Eq
import cats.effect.Concurrent
import cats.implicits.catsSyntaxTuple2Semigroupal
import engine.core.domain.GuessResult
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core
import engine.service.core.GamePlay.GamePlayState
import engine.service.core.{DefaultGamePlay, DefaultGuessGameAnalyzer, GameConfig, GameSecretGenerator, GuessAnalyzer}

object GameService {
  final class PartiallyApplied[F[_]](val dummy: Boolean = true) extends AnyVal {
    def apply[S: GameConfig, G: Eq, FB](
      secretGenerator: GameSecretGenerator[F, S, G],
      feedbackGuessAnalyzer: GuessAnalyzer[G, GamePlayState[G], FB]
    )(implicit C: Concurrent[F]): core.GameService[F, S, G, GuessResultWithFeedback[GuessResult[G], FB]] = {
      core.GameService.make(
        secretGenerator,
        (DefaultGuessGameAnalyzer.make[G], feedbackGuessAnalyzer).mapN(GuessResultWithFeedback.apply),
        DefaultGamePlay.make[F, G, GuessResultWithFeedback[GuessResult[G], FB]]
      )
    }
  }

  def make[F[_]] = new PartiallyApplied[F]
}
