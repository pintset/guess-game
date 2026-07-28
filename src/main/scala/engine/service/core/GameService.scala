package engine.service.core

import cats.Eq
import cats.effect.Concurrent
import cats.implicits.{catsSyntaxTuple2Semigroupal, toFlatMapOps, toFunctorOps}
import engine.core.domain.GuessResult
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core.GamePlay.GamePlayState

trait GameService[F[_], S, G, R] {
  def createGame(settings: S): F[GamePlay[F, G, R]]
}

object GameService {
  // TODO Просто сделай потом тип NumberOfAttempts вместо Int, и будет всё понятно. Что-то вроде
  type NumberOfAttempts = Int
  type GamePlayFactory[F[_], G, R, V] = (G, NumberOfAttempts, GuessAnalyzer[G, V, R]) => F[GamePlay[F, G, R]]

  //    final class PartiallyApplied[F[_]](val dummy: Boolean = true) extends AnyVal {
  //      def apply[G, R, V](
  //        secretGenerator: GameSecretGenerator[F, G],
  //        gamePlayFactory: GamePlayFactory[F, G, R, V]
  //      )(implicit C: Concurrent[F]): GameService[F, G, R, V] =
  //        new GameService[F, G, R, V] {
  //          def createGame: F[GamePlay[F, G, R, V]] =
  //            secretGenerator.generateSecret >>= gamePlayFactory.buildGamePlay
  //        }
  //    }
  //
  //    def make[F[_]] = new PartiallyApplied[F]

  // TODO Это оставим как интерпретатор
  // Т.е. у тебя есть несколько реализаций (к примеру, у тебя есть GameService клиентский)
  def make[F[_]: Concurrent, S: GameConfig, G, R, V](
    secretGenerator: GameSecretGenerator[F, S, G],
    guessAnalyzer: GuessAnalyzer[G, V, R],
    gamePlayFactory: GamePlayFactory[F, G, R, V]
  ): GameService[F, S, G, R] =
    settings => {
      // Можно абстрагировать секрет. Ввести конкретный тип, GameContext[G]
      for {
        secret   <- secretGenerator.generateSecret(settings)
        gamePlay <- gamePlayFactory(secret, GameConfig[S].maxAttempts(settings), guessAnalyzer)
      } yield gamePlay
    }
}

object DefaultGameService {
  final class PartiallyApplied[F[_]](val dummy: Boolean = true) extends AnyVal {
    def apply[S: GameConfig, G: Eq, FB](
      secretGenerator: GameSecretGenerator[F, S, G],
      feedbackGuessAnalyzer: GuessAnalyzer[G, GamePlayState[G], FB]
    )(implicit C: Concurrent[F]): GameService[F, S, G, GuessResultWithFeedback[GuessResult[G], FB]] = {
      GameService.make(
        secretGenerator,
        (DefaultGuessGameAnalyzer.make[G], feedbackGuessAnalyzer).mapN(GuessResultWithFeedback.apply),
        DefaultGamePlay.make[F, G, GuessResultWithFeedback[GuessResult[G], FB]]
      )
    }
  }

  def make[F[_]] = new PartiallyApplied[F]

  //    def make[F[_]: Concurrent, S: GameConfig, G: Eq, FB](
  //      secretGenerator: GameSecretGenerator[F, S, G],
  //      feedbackGuessAnalyzer: GuessAnalyzer[G, GamePlayState[G], FB]
  //    ) =
  //      GameService.make(
  //        secretGenerator,
  //        (DefaultGuessGameAnalyzer.make[G], feedbackGuessAnalyzer).mapN(GuessResultWithFeedback.apply),
  //        DefaultGamePlay.make[F, G, GuessResultWithFeedback[GuessResult[G], FB]]
  //      )
}