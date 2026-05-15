package engine.core

import cats._
import cats.implicits._
import engine.service.core.{GameContextBuilder, GamePlay, GamePlayBuilder, GameService, GameSettings, GameStatus, GameTerminal, GuessParser}
import engine.core.syntax._

trait GuessGameApp[F[_]] {
  implicit def F: Monad[F]

  type Settings
  type Guess
  type GuessResult

  def gameSettings: GameSettings[F, Settings]
  def gameService: GameService[F, Settings, Guess, GuessResult]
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

trait HasContext[F[_]] { self: GuessGameApp[F] =>
  type Context

  def gameContextBuilder: GameContextBuilder[F, Settings, Context]
  def gamePlayBuilder: GamePlayBuilder[F, Context, Guess, GuessResult]

  override val gameService: GameService[F, Settings, Guess, GuessResult] = new GameService[F, Settings, Guess, GuessResult] {
    override def createGame(gameSettings: Settings): F[GamePlay[F, Guess, GuessResult]] = {
      gameContextBuilder.buildContext(gameSettings) >>= gamePlayBuilder.buildGamePlay
    }
  }
}

trait GuessGameWithContextApp[F[_]] extends GuessGameApp[F] with HasContext[F]