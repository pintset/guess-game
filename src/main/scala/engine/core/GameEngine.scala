package engine.core

import cats._
import cats.implicits._
import cats.mtl._
import engine.core.domain.GuessResult
import engine.service.core.{GamePlay, GameStatus, GameTerminal}

object GameEngine {
  def gameLoop[F[_]: Monad, Guess, GuessResult](terminal: GameTerminal[F, Guess, GuessResult], gamePlay: GamePlay[F, Guess, GuessResult], gameStatus: GameStatus[GuessResult]): F[GuessResult] =
    terminal.getNextGuess
      .flatMap(gamePlay.guess)
      .flatTap(terminal.showGuessResult)
      // .iterateUntil(_.gameIsFinished)
      .iterateUntil(guessResult => gameStatus.gameIsFinished(guessResult))

  def program[F[_]: Monad, Guess, GuessResult](implicit ask: Ask[F, Services[F, Guess, GuessResult]], gameStatus: GameStatus[GuessResult]): F[GuessResult] =
    ask.ask >>= { env =>
      for {
        settings <- env.gameSettings.getSettings
        gamePlayService <- env.gameService.createGame(settings) // createGame было

        guessResult <- gameLoop[F, Guess, GuessResult](env.terminal, gamePlayService, gameStatus)
      } yield guessResult
    }
}