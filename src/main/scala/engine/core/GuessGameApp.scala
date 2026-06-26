package engine.core

import cats._
import cats.implicits._
import engine.service.core.{GameContextBuilder, GamePlay, GamePlayBuilder, GameService, GameSettings, GameStatus, GameTerminal}
import engine.core.syntax._

// Headless Game
trait GameEngine[F[_], S, G, R] {
  def gameService: GameService[F, S, G, R]
  def gameStatus: GameStatus[R]
}

trait GuessGameApp[F[_]] {
  type Settings
  type Guess
  type GuessResult

  def gameSettings: GameSettings[F, Settings]
  def engine: GameEngine[F, Settings, Guess, GuessResult]
  def terminal: GameTerminal[F, Guess, GuessResult]

  private def play(game: GamePlay[F, Guess, GuessResult])(implicit F: Monad[F]): F[GuessResult] =
    terminal.getNextGuess
      .flatMap(game.makeGuess)
      .flatTap(terminal.showGuessResult)
      .iterateUntil(engine.gameStatus.gameIsFinished)

  def run(implicit F: Monad[F]): F[GuessResult] =
    gameSettings.getSettings >>= engine.gameService.createGame >>= play
}

object GuessGameApp {
  type Aux[F[_], S, G, R] = GuessGameApp[F] {
    type Settings = S
    type Guess = G
    type GuessResult = R
  }
}

// TODO Вот это можно сделать трейтом, и подмешивать. Оно не везде будет.
abstract class GameEngineWithContext[F[_]: Monad, S, G, R, C] extends GameEngine[F, S, G, R] {
  def gameContextBuilder: GameContextBuilder[F, S, C]
  def gamePlayBuilder: GamePlayBuilder[F, G, R, C]

  val gameService: GameService[F, S, G, R] = new GameService[F, S, G, R] {
    override def createGame(gameSettings: S): F[GamePlay[F, G, R]] = {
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