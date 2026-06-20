package engine.core

import cats._
import cats.implicits._
import engine.service.core.{GameContextBuilder, GamePlay, GamePlayBuilder, GameService, GameSettings, GameStatus, GameTerminal}
import engine.core.syntax._

trait GameModule {
  type Settings
  type Guess
  type GuessResult
}

abstract class GuessGameApp[F[_], M <: GameModule] {
  type Settings = M#Settings
  type Guess = M#Guess
  type GuessResult = M#GuessResult

  implicit def F: Monad[F]

  def gameSettings: GameSettings[F, Settings]
  def gameService: GameService[F, Settings, Guess, GuessResult]

  implicit val gameStatus: GameStatus[GuessResult]

  private def play(game: GamePlay[F, Guess, GuessResult])(implicit terminal: GameTerminal[F, Guess, GuessResult]): F[GuessResult] =
    terminal.getNextGuess
      .flatMap(game.makeGuess)
      .flatTap(terminal.showGuessResult)
      .iterateUntil(_.gameIsFinished)

  def run(implicit terminal: GameTerminal[F, Guess, GuessResult]): F[GuessResult] =
    gameSettings.getSettings >>= gameService.createGame >>= play
}

trait GameModuleWithContext extends GameModule {
  type Context
}

// TODO Вот это можно сделать трейтом, и подмешивать. Оно не везде будет.
abstract class GuessGameWithContextApp[F[_], M <: GameModuleWithContext] extends GuessGameApp[F, M] {
  type Context = M#Context

  implicit def F: Monad[F]

  def gameContextBuilder: GameContextBuilder[F, Settings, Context]
  def gamePlayBuilder: GamePlayBuilder[F, Guess, GuessResult, Context]

  val gameService: GameService[F, Settings, Guess, GuessResult] = new GameService[F, Settings, Guess, GuessResult] {
    override def createGame(gameSettings: Settings): F[GamePlay[F, Guess, GuessResult]] = {
      gameContextBuilder.buildContext(gameSettings) >>= gamePlayBuilder.buildGamePlay
    }
  }
}