package game.number.distributed.server.service

import cats.effect.Ref
import cats.effect.kernel.Sync
import cats.implicits.{toFlatMapOps, toFunctorOps}
import engine.core.domain.GameId
import engine.core.syntax.GuessResultOps
import engine.service.core.{GamePlay, GameService, GameStatus}
import engine.service.core.GameSession.GameSessionState
import game.number.distributed.client.GuessGameApi

import java.util.UUID

object ServerGuessGameApi {
  def make[F[_]: Sync: Ref.Make, S, G, R: GameStatus](gameService: GameService[F, S, G, R]) =
    Ref.of[F, GameSessionState[GamePlay[F, G, R]]](GameSessionState.empty).map { gameSessionState =>
      new GuessGameApi[F, S, G, R] {
        def startGame(settings: S): F[GameId] =
          for {
            gameId <- Sync[F].delay(GameId(UUID.randomUUID()))
            gamePlay <- gameService.createGame(settings)

            _ <- gameSessionState.update(games =>
              games.updateGame(gameId, gamePlay)
            )
          } yield gameId

        def guess(gameId: GameId, guess: G): F[R] =
          for {
            gamePlays <- gameSessionState.get
            gamePlay = gamePlays.getGame(gameId)

            // Что такое здесь GamePlay?
            guessResult <- gamePlay.makeGuess(guess)

            _ <-
              if (guessResult.gameIsFinished)
                gameSessionState.update { games => games.removeGame(gameId) }
              else
                Sync[F].unit

          } yield guessResult
      }
  }
}

