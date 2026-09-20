import cats._
import cats.implicits._
import engine.core.service.{GamePlay, GameSettings, GameStatus, GameTerminal}
import engine.core.syntax._

trait GameService[F[_], Guess, GuessResult] {
  def createGame: F[GamePlay[F, Guess, GuessResult]]
}

trait GuessGameApp[F[_]] {
  implicit def F: Monad[F]

  type Guess
  type GuessResult

  def gameService: GameService[F, Guess, GuessResult]
  def terminal: GameTerminal[F, Guess, GuessResult]

  implicit val gameStatus: GameStatus[GuessResult]

  private def play(game: GamePlay[F, Guess, GuessResult]): F[GuessResult] =
    terminal.getNextGuess
      .flatMap(game.makeGuess)
      .flatTap(terminal.showGuessResult)
      .iterateUntil(_.gameIsFinished)

  def run: F[GuessResult] =
    gameService.createGame >>= play
}

trait GameServiceWithSettings[F[_], Guess, GuessResult] {
  self: GameService[F, Guess, GuessResult] =>

  implicit def F: Monad[F]

  type Settings
  def gameSettings: GameSettings[F, Settings]



  abstract override def createGame: F[GamePlay[F, Guess, GuessResult]] =
    gameSettings.getSettings >>= self.createGame

}