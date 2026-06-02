package engine.core

import cats._
import cats.implicits._
import engine.service.core.{GameContextBuilder, GamePlay, GamePlayBuilder, GameService, GameSettings, GameStatus, GameTerminal}
import engine.core.syntax._

abstract class GuessGameApp[F[_]] {
  type Settings
  type Guess
  type GuessResult

  implicit def F: Monad[F]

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

//object GuessGameApp {
//  type Aux[F[_], S, G, R] = GuessGameApp[F] {
//    type Settings = S
//    type Guess = G
//    type GuessResult = R
//  }
//}

// TODO Вот это можно сделать трейтом, и подмешивать. Оно не везде будет.
abstract class GuessGameWithContextApp[F[_]] extends GuessGameApp[F] {
  type Context

  implicit def F: Monad[F]

  def gameContextBuilder: GameContextBuilder[F, Settings, Context]
  def gamePlayBuilder: GamePlayBuilder[F, Context, Guess, GuessResult]

  val gameService: GameService[F, Settings, Guess, GuessResult] = new GameService[F, Settings, Guess, GuessResult] {
    override def createGame(gameSettings: Settings): F[GamePlay[F, Guess, GuessResult]] = {
      gameContextBuilder.buildContext(gameSettings) >>= gamePlayBuilder.buildGamePlay
    }
  }
}

//object GuessGameWithContextApp {
//  type Aux[F[_], S, G, R, C] = GuessGameWithContextApp[F] {
//    type Settings = S
//    type Guess = G
//    type GuessResult = R
//    type Context = C
//  }
//}