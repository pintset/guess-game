package engine.core.services

import cats.FlatMap
import cats.implicits.{toFlatMapOps, toFunctorOps}
import engine.core.domain.GameConfig
import engine.core.services.GuessAnalyzer.GuessAnalyzer

trait GameService[F[_], S, G, R] {
  def createGame(settings: S): F[GamePlay[F, G, R]]
}

object GameService {
  private type NumberOfAttempts = Int
  private type GamePlayFactory[F[_], G, V, R] = (G, NumberOfAttempts, GuessAnalyzer[G, V, R]) => F[GamePlay[F, G, R]]

  def make[F[_]: FlatMap, S: GameConfig, G, V, R](
    secretGenerator: GameSecretGenerator[F, S, G],
    guessAnalyzer: GuessAnalyzer[G, V, R],
    gamePlayFactory: GamePlayFactory[F, G, V, R]
  ): GameService[F, S, G, R] =
    settings =>
      for {
        secret   <- secretGenerator.generateSecret(settings)
        gamePlay <- gamePlayFactory(secret, GameConfig[S].maxAttempts(settings), guessAnalyzer)
      } yield gamePlay
}