package engine.core

import cats._
import cats.implicits._
import engine.service.core.{GameContextBuilder, GamePlay, GamePlayBuilder, GameService, GameSettings, GameStatus, GameTerminal, GameTerminal2}
import engine.core.syntax._

trait GameProtocol {
  type Settings
  type Guess
  type GuessResult
}

abstract class GuessGameApp[F[_], P <: GameProtocol] {
  type Settings = P#Settings
  type Guess = P#Guess
  type GuessResult = P#GuessResult

  implicit def F: Monad[F]

  def gameSettings: GameSettings[F, Settings]
  def gameService: GameService[F, Settings, Guess, GuessResult]

  implicit val gameStatus: GameStatus[GuessResult]

  private def play(game: GamePlay[F, Guess, GuessResult])(implicit terminal: GameTerminal2[F, P]): F[GuessResult] =
    terminal.getNextGuess
      .flatMap(game.makeGuess)
      .flatTap(terminal.showGuessResult)
      .iterateUntil(_.gameIsFinished)

  def run(implicit terminal: GameTerminal2[F, P]): F[GuessResult] =
    gameSettings.getSettings >>= gameService.createGame >>= play
}

// TODO Вот это можно сделать трейтом, и подмешивать. Оно не везде будет.
abstract class GuessGameWithContextApp[F[_], P <: GameProtocol] extends GuessGameApp[F, P] {
  implicit def F: Monad[F]

  type Context

  def gameContextBuilder: GameContextBuilder[F, Settings, Context]
  def gamePlayBuilder: GamePlayBuilder[F, Guess, GuessResult, Context]

  val gameService: GameService[F, Settings, Guess, GuessResult] = new GameService[F, Settings, Guess, GuessResult] {
    override def createGame(gameSettings: Settings): F[GamePlay[F, Guess, GuessResult]] = {
      gameContextBuilder.buildContext(gameSettings) >>= gamePlayBuilder.buildGamePlay
    }
  }
}