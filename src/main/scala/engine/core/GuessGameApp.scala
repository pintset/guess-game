package engine.core

import cats._
import cats.effect.std.Console
import cats.implicits._
import engine.service.core.{GamePlay, GameService, GameSettings, GameStatus, GameTerminal, GuessParser}
import engine.core.syntax._

case class GuessGameApp[F[_]: Monad, S, G, R: GameStatus](
  gameSettings: GameSettings[F, S],
  gameService: GameService[F, S, G, R],
  makeTerminal: S => GameTerminal[F, G, R]
) {
  private def playGame(terminal: GameTerminal[F, G, R])(game: GamePlay[F, G, R]): F[Unit] =
    terminal.getNextGuess
      .flatMap(game.makeGuess)
      .flatTap(terminal.showGuessResult)
      .iterateUntil(_.gameIsFinished)
      .void

  def run: F[Unit] =
    gameSettings.getSettings >>= { settings =>
      val terminal = makeTerminal(settings)
      gameService.createGame(settings) >>= playGame(terminal)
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