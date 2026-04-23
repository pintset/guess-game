package client.app

import cats._
import cats.implicits._
import cats.effect._
import cats.effect.implicits._
import cats.data.StateT
import cats.mtl.Ask
import cats.mtl.syntax.all._
import client.app.Configuration.{AppOp, Guess, MyComposedF, readEnv}
import client.app.Syntax._
import client.model.domain
import client.model.domain.{GameSettings, GuessFeedback, GuessResult}
import client.model.domain.GuessFeedback.Greater
import client.service.{GamePlayService, GameTerminal}
import client.service.GameService.{GameServiceOp, GamesState}

object App {
  def gameLoop[F[_]: Monad, Guess](terminal: GameTerminal[F, Guess, GuessResult], gamePlay: GamePlayService[F, Guess]): F[GuessResult[Guess]] =
    terminal.getNextGuess
      .flatMap(gamePlay.guess)
      .flatTap(terminal.showGuessResult)
      .iterateUntil(_.gameIsFinished)

  def program[F[_]: Monad, Guess](implicit ask: Ask[F, Services[F, Guess]]): F[GuessResult[Guess]] = {
    ask.ask >>= { env =>
      for {
        settings <- env.gameSettingsProvider.getSettings
        gamePlayService <- env.gameService.createGame(settings)

        guessResult <- gameLoop[F, Guess](env.terminal, gamePlayService)
      } yield guessResult
    }
  }

  def run(): MyComposedF[GuessResult[Guess]] = {
    program[MyComposedF, Configuration.Guess]
  }
}
