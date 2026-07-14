package engine.service.core

import cats._
import cats.implicits._
import cats.mtl._
import engine.core.domain.{GameResult, GuessResult}
import engine.core.syntax.GuessResultOps
import engine.service.core.GamePlay.GamePlayState

// TODO данному сервису, через имплиститы, можено присоединить gameLoop
// И добавить функцию play. Получится условно:
// val game = createGame(gameSettings)
// val gameResult = game.play() (play запускает этот самый gameLoop)
trait GamePlay[F[_], G, R, S] {
  def makeGuess(guess: G): F[R]
  def snapshot: F[S]
}

// Реализация GamePlay здесь будет СЕРВЕРНАЯ. Но указания на этого никакого не будет. Это будет
// как-бы обычная реализация. Просто потом сделаем сверху клиент-серверный слой. Тоже общий.
object GamePlay {
  // User Story (Program)
  def playGame[F[_]: Monad, G, R: GameStatus, S](game: GamePlay[F, G, R, S], terminal: GameTerminal[F, G, R]): F[R] =
    terminal.getNextGuess
      .flatMap(game.makeGuess)
      .flatTap(terminal.showGuessResult)
      .iterateUntil(_.gameIsFinished)

  implicit class GamePlayOps[F[_]: Monad, G, R: GameStatus, S](val game: GamePlay[F, G, R, S]) {
    def play(terminal: GameTerminal[F, G, R]): F[R] =
      playGame(game, terminal)
  }

  // Ниже у нас идёт интерпретатор.

  // TODO attemptsLeft as setting
  // Серверный GamePlayState.
  // Храним его извне, как внешнюю варку (Stateful), т.к. используем ФП.
  case class GamePlayState[A](attemptsLeft: Int, guesses: List[A]) {
    def addGuess(guess: A): GamePlayState[A] =
      // Number of attempts 5 - 1. Так проверка идет после первого хода
      // Т.е. получается что как минимум одна попытка сделать один ход всегда существует
      // Тут в итоге потребуются сеттинги
      copy(attemptsLeft = attemptsLeft - 1, guesses = guess :: guesses)
  }

  object GamePlayState {
    def initial[A] = GamePlayState[A](4, List.empty)
  }
}

// Единственное что у меня требует стейт в текущей реализации. Это вот эта штука.
// Вот этот интерпретатор. Больше — ничего. Она вызывает S.modify
object DefaultGamePlay {
  // TODO Тут (в Stateful) доступны всякие inspect и прочее. Подумай чтобы использовать
  // TODO. Rename: StepResult ???
  def make[F[_]: FlatMap, G: Eq](secret: G)(implicit S: Stateful[F, GamePlayState[G]]): GamePlay[F, G, GuessResult[G], GamePlayState[G]] = new GamePlay[F, G, GuessResult[G], GamePlayState[G]] {
    def makeGuess(guess: G): F[GuessResult[G]] = {
      def evalGuessResult(gamePlayState: GamePlayState[G]): GuessResult[G] =
        if (secret === guess)
          GuessResult.GameFinished(GameResult.Won)
        else if (gamePlayState.attemptsLeft == 0)
          GuessResult.GameFinished(GameResult.Lost(secret))
        else
          GuessResult.AttemptsAvailable

      for {
        guessResult <- S.inspect(state => evalGuessResult(state))
        _ <- S.modify(_.addGuess(guess))
      } yield guessResult
    }

    def snapshot: F[GamePlayState[G]] =
      S.get
  }
}
