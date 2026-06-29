package engine.core

import cats._
import cats.implicits._
import engine.service.core.{GameContextBuilder, GamePlay, GamePlayBuilder, GameService, GameSettings, GameStatus, GameTerminal}
import engine.core.syntax._

trait GuessGameApp[F[_]] {
  type Settings
  type Guess
  type GuessResult

  def gameSettings: GameSettings[F, Settings]
  def gameService: GameService[F, Settings, Guess, GuessResult] // Headless Game
  def terminal: GameTerminal[F, Guess, GuessResult]

  def run(implicit F: Monad[F], gameStatus: GameStatus[GuessResult]): F[GuessResult] = {
    def play(game: GamePlay[F, Guess, GuessResult]): F[GuessResult] =
      terminal.getNextGuess
        .flatMap(game.makeGuess)
        .flatTap(terminal.showGuessResult)
        .iterateUntil(gameStatus.gameIsFinished)

    gameSettings.getSettings >>= gameService.createGame >>= play
  }
}

object GuessGameApp {
  type Aux[F[_], S, G, R] = GuessGameApp[F] {
    type Settings = S
    type Guess = G
    type GuessResult = R
  }
}

//// TODO Вот это можно сделать трейтом, и подмешивать. Оно не везде будет.
//trait GuessGameWithContextApp[F[_]] extends GuessGameApp[F] {
//  type Context
//
//  def gameContextBuilder: GameContextBuilder[F, Settings, Context]
//  def gamePlayBuilder: GamePlayBuilder[F, Guess, GuessResult, Context]
//
//  val gameService: GameService[F, Settings, Guess, GuessResult] = new GameService[F, Settings, Guess, GuessResult] {
//    override def createGame(gameSettings: Settings): F[GamePlay[F, Guess, GuessResult]] = {
//      gameContextBuilder.buildContext(gameSettings) >>= gamePlayBuilder.buildGamePlay
//    }
//  }
//}