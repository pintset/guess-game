package engine.core

import cats._
import cats.effect.Temporal
import cats.effect.std.Console
import cats.implicits._
import engine.core.domain.GuessResult.AttemptsAvailable.gameIsFinished
import engine.service.core.{GamePlay, GameService, GameSettings, GameStatus, GameTerminal, GuessParser}
import engine.core.syntax._

//final case class GuessGameApp[F[_]: Monad, S, G, R: GameStatus](
//  gameSettings: GameSettings[F, S],
//  gameService: GameService[F, S, G, R],
//  gameTerminal: GameTerminal[F, G, R]
//) {
//  def run: F[R] =
//    gameSettings.getSettings >>= gameService.createGame >>= { game => game.play(gameTerminal) }
//}

// TODO Monad и GameStatus требуется play. Иначе будет достаточно FlatMap
// Может быть есть смысл перенести сюда play? Почему? Потому что
// это именно так играется игра с терминалом.
case class GuessGameApp[F[_]: Monad, S, G, R: GameStatus](
  gameSettings: GameSettings[F, S],
  gameService: GameService[F, S, G, R],
  makeTerminal: S => GameTerminal[F, G, R]
) {
  protected def playGame(terminal: GameTerminal[F, G, R])(game: GamePlay[F, G, R]): F[R] =
    terminal.getNextGuess
      .flatMap(game.makeGuess)
      .flatTap(terminal.showGuessResult)
      .iterateUntil(_.gameIsFinished)

  def run: F[R] = {
    for {
      settings <- gameSettings.getSettings
      terminal = makeTerminal(settings)
      result <- gameService.createGame(settings) >>= playGame(terminal)
    } yield result
  }
}

object ConsoleHost {
  final class PartiallyApplied[F[_]](val dummy: Boolean = true) extends AnyVal {
    def apply[S, G, R: GameStatus: Show](
      gameService: GameService[F, S, G, R],
      gameSettings: GameSettings[F, S],
      makeParser: S => GuessParser[F, G]
    )(implicit M: MonadThrow[F], C: Console[F]): GuessGameApp[F, S, G, R] = GuessGameApp[F, S, G, R](
      gameSettings,
      gameService,
      settings => GameTerminal.make(makeParser(settings))
    )
  }

  def make[F[_]] = new PartiallyApplied[F]
}



//final case class GuessGameApp[F[_]: Monad, S, G, R: GameStatus](
//  gameSettings: GameSettings[F, S],
//  gameService: GameService[F, S, G, R],
//  gameTerminal: GameTerminal[F, G, R]
//) {
//  def run: F[R] =
//    gameSettings.getSettings >>= gameService.createGame >>= { game => game.play(gameTerminal) }
//}


//trait GuessGameApp[F[_]] {
//  type Guess
//  type GuessResult
//
//  // def gameSettings: GameSettings[F, Settings] // Settings можно сделать частью gameService – иногда они есть, иногда их нет.
//                                              // Тогда всё что будет делать GameService, это создавать GamePlay: F[GamePlay[F, G, R]]
//                                              // И вот к нему нужно где-то добавлять терминал и цикл, а где-то не нужно.
//                                              // По идее, к GamePlay ты сможешь добавить и терминал с очередями
//  def gameService: GameService[F, Guess, GuessResult] // Headless Game Builder
//  def terminal: GameTerminal[F, Guess, GuessResult]
//
//  def run(implicit F: Monad[F], gameStatus: GameStatus[GuessResult]): F[GuessResult] = {
//    def play(game: GamePlay[F, Guess, GuessResult]): F[GuessResult] =
//      terminal.getNextGuess
//        .flatMap(game.makeGuess)
//        .flatTap(terminal.showGuessResult)
//        .iterateUntil(gameStatus.gameIsFinished)
//
//    gameService.createGame >>= play
//  }
// }

//trait GuessGameAppNoSettings[F[_]] {
//  type Guess
//  type GuessResult
//
//  def gameService: GameServiceNew[F, Guess, GuessResult] // Headless Game Builder
//  def terminal: GameTerminal[F, Guess, GuessResult]
//
//  def run(implicit F: Monad[F], gameStatus: GameStatus[GuessResult]): F[GuessResult] = {
//    def play(game: GamePlay[F, Guess, GuessResult]): F[GuessResult] =
//      terminal.getNextGuess
//        .flatMap(game.makeGuess)
//        .flatTap(terminal.showGuessResult)
//        .iterateUntil(gameStatus.gameIsFinished)
//
//    gameService.createGame >>= play
//  }
// }

//object GuessGameApp {
//  type Aux[F[_], S, G, R] = GuessGameApp[F] {
//    type Settings = S
//    type Guess = G
//    type GuessResult = R
//  }
//}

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