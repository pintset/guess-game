package engine.core

import cats._
import cats.implicits._
import engine.service.core.{GamePlay, GameService, GameSettings, GameStatus, GameTerminal}
import engine.core.syntax._

trait GuessGameApp[F[_]] {
  implicit def F: Monad[F]

  type Settings
  type Context
  type Guess
  type GuessResult

  def gameSettings: GameSettings[F, Settings]
  def gameService: GameService[F, Settings, Context, Guess, GuessResult]
  def terminal: GameTerminal[F, Guess, GuessResult]

  implicit val gameStatus: GameStatus[GuessResult]

  private def play(game: GamePlay[F, Guess, GuessResult]): F[GuessResult] =
    terminal.getNextGuess
      .flatMap(game.makeGuess)
      .flatTap(terminal.showGuessResult)
      .iterateUntil(_.gameIsFinished)

  def run: F[GuessResult] =
    gameSettings.getSettings >>= gameService.createGame >>= play
}

object GuessGameApp {

}