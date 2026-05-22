package engine.core

import cats._
import cats.implicits._
import engine.core.HasContext.GameProtocolWithContext
import engine.service.core.{GameContextBuilder, GamePlay, GamePlayBuilder, GameService, GameSettings, GameStatus, GameTerminal, GuessParser}
import engine.core.syntax._

trait GameProtocol {
  type Settings
  type Guess
  type GuessResult
}

trait GuessGameApp[F[_], P <: GameProtocol] {
  implicit def F: Monad[F]

  def gameSettings: GameSettings[F, P#Settings]
  def gameService: GameService[F, P#Settings, P#Guess, P#GuessResult]
  def terminal: GameTerminal[F, P#Guess, P#GuessResult]

  implicit val gameStatus: GameStatus[P#GuessResult]

  private def play(game: GamePlay[F, P#Guess, P#GuessResult]): F[P#GuessResult] =
    terminal.getNextGuess
      .flatMap(game.makeGuess)
      .flatTap(terminal.showGuessResult)
      .iterateUntil(_.gameIsFinished)

  def run: F[P#GuessResult] =
    gameSettings.getSettings >>= gameService.createGame >>= play
}

trait ContextGameProtocol {
  type Context
}

trait HasContext[F[_], P <: GameProtocolWithContext] { // self: GuessGameApp[F, P] =>
  implicit def F: Monad[F]

  def gameContextBuilder: GameContextBuilder[F, P#Settings, P#Context]
  def gamePlayBuilder: GamePlayBuilder[F, P#Context, P#Guess, P#GuessResult]

  val gameService: GameService[F, P#Settings, P#Guess, P#GuessResult] = new GameService[F, P#Settings, P#Guess, P#GuessResult] {
    override def createGame(gameSettings: P#Settings): F[GamePlay[F, P#Guess, P#GuessResult]] = {
      gameContextBuilder.buildContext(gameSettings) >>= gamePlayBuilder.buildGamePlay
    }
  }
}

object HasContext {
  type GameProtocolWithContext = GameProtocol with ContextGameProtocol
}

trait GuessGameWithContextApp[F[_], P <: GameProtocolWithContext] extends GuessGameApp[F, P] with HasContext[F, P]