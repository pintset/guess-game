package engine.core.programs

import cats._
import cats.implicits._
import engine.core.domain.GameStatus
import engine.core.domain.result.GuessResult.GuessResultOps
import engine.core.effects.Terminal
import engine.core.services._

//case class GuessGame[F[_]: Monad, S, G, R: GameStatus](
//  gameSettings: GameSettings[F, S],
//  gameService: GameService[F, S, G, R],
//  makeTerminal: S => GameTerminal[F, G, R]
//) {
//  private def playGame(terminal: GameTerminal[F, G, R])(game: GamePlay[F, G, R]): F[Unit] =
//    terminal.getGuess
//      .flatMap(game.makeGuess)
//      .flatTap(terminal.displayGuessResult)
//      .iterateUntil(_.gameIsFinished)
//      .void
//
//  def run: F[Unit] =
//    gameSettings.getSettings >>= { settings =>
//      val terminal = makeTerminal(settings)
//      gameService.createGame(settings) >>= playGame(terminal)
//    }
//}
//
//object GuessGame {
//  final class PartiallyApplied[F[_]](val dummy: Boolean = true) extends AnyVal {
//    def apply[S, G, R: GameStatus: Show](
//      gameService: GameService[F, S, G, R],
//      gameSettings: GameSettings[F, S],
//      makeParser: S => GuessParser[F, G]
//    )(implicit M: MonadThrow[F], T: Terminal[F]): GuessGame[F, S, G, R] = GuessGame[F, S, G, R](
//      gameSettings,
//      gameService,
//      settings => GameTerminal.make(makeParser(settings))
//    )
//  }
//
//  def mkConsoleGame[F[_]] = new PartiallyApplied[F]
//}

case class GuessGame[F[_]: Monad, S, G, R: GameStatus](
  gameSettings: GameSettings[F, S],
  gameService: GameService[F, S, G, R],
  makeTerminal: S => F[GameTerminal[F, G, R]]
) {
  private def playGame(game: GamePlay[F, G, R], terminal: GameTerminal[F, G, R]): F[Unit] =
    terminal.getGuess
      .flatMap(game.makeGuess)
      .flatTap(terminal.displayGuessResult)
      .iterateUntil(_.gameIsFinished)
      .void

  def run: F[Unit] =
    gameSettings.getSettings >>= { settings =>
      makeTerminal(settings) >>= { terminal =>
        gameService.createGame(settings) >>= { playGame(_, terminal) }
      }
    }
}

object GuessGame {
  final class PartiallyApplied[F[_]](val dummy: Boolean = true) extends AnyVal {
    def apply[S, G, R: GameStatus: Show](
      gameService: GameService[F, S, G, R],
      gameSettings: GameSettings[F, S],
      makeParser: S => F[GuessParser[F, G]]
    )(implicit M: MonadThrow[F], T: Terminal[F]): GuessGame[F, S, G, R] = GuessGame[F, S, G, R](
      gameSettings,
      gameService,
      settings => makeParser(settings).map(GameTerminal.make[F, G, R])
    )
  }

  def mkConsoleGame[F[_]] = new PartiallyApplied[F]
}