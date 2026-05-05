package engine.core

import cats._
import cats.implicits._
import cats.mtl._
import engine.core.domain.GuessResult
import engine.service.core.{GamePlay, GameTerminal}

object GameEngine {
  def gameLoop[F[_]: Monad, Guess](terminal: GameTerminal[F, Guess, GuessResult], gamePlay: GamePlay[F, Guess]): F[GuessResult[Guess]] =
    terminal.getNextGuess
      .flatMap(gamePlay.guess)
      .flatTap(terminal.showGuessResult)
      .iterateUntil(_.gameIsFinished)

  def program[F[_]: Monad, Guess](implicit ask: Ask[F, Services[F, Guess]]): F[GuessResult[Guess]] =
    ask.ask >>= { env =>
      for {
        settings <- env.gameSettings.getSettings
        gamePlayService <- env.gameService.createGame(settings) // createGame было

        guessResult <- gameLoop[F, Guess](env.terminal, gamePlayService)
      } yield guessResult
    }
}