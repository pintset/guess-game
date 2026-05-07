package engine.core

import cats._
import cats.implicits._
import cats.mtl._
import engine.service.core.{GamePlay, GameStatus, GameTerminal}
import engine.core.syntax._

object GameEngine {
  def gameLoop[F[_]: Monad, Guess, GuessResult](terminal: GameTerminal[F, Guess, GuessResult], gamePlay: GamePlay[F, Guess, GuessResult])(implicit gameStatus: GameStatus[GuessResult]): F[GuessResult] =
    terminal.getNextGuess
      .flatMap(gamePlay.makeGuess)
      .flatTap(terminal.showGuessResult)
      .iterateUntil(_.gameIsFinished)

  def program[F[_]: Monad, Guess, GuessResult](implicit ask: Ask[F, Services[F, Guess, GuessResult]], gameStatus: GameStatus[GuessResult]): F[GuessResult] =
    ask.ask >>= { env =>
      for {
        settings <- env.gameSettings.getSettings
        gamePlayService <- env.gameService.createGame(settings) // createGame было

        guessResult <- gameLoop[F, Guess, GuessResult](env.terminal, gamePlayService)
      } yield guessResult
    }
}