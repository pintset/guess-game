package engine.service.core

import cats._
import cats.implicits._
import cats.mtl._
import engine.core.domain.{GameResult, GuessResult}
import engine.core.helper.HasAnswer

// TODO данному сервису, через имплиститы, можено присоединить gameLoop
// И добавить функцию play. Получится условно:
// val game = createGame(gameSettings)
// val gameResult = game.play() (play запускает этот самый gameLoop)
trait GamePlay[F[_], A] {
  type Guess = A
  def guess(guessVal: Guess): F[GuessResult[Guess]]
}

// Реализация GamePlay здесь будет СЕРВЕРНАЯ. Но указания на этого никакого не будет. Это будет
// как-бы обычная реализация. Просто потом сделаем сверху клиент-серверный слой. Тоже общий.
object GamePlay {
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

  // TODO Тут (в Stateful) доступны всякие inspect и прочее. Подумай чтобы использовать
  // TODO. Rename: StepResult ???
  def make[F[_]: FlatMap: HasAnswer[*[_], Guess]: Stateful[*[_], GamePlayState[Guess]], Guess: Eq]: GamePlay[F, Guess] = new GamePlay[F, Guess] {
    def guess(guessVal: Guess): F[GuessResult[Guess]] = {
      def evalGuessResult(gamePlayState: GamePlayState[Guess], answer: Guess): GuessResult[Guess] =
        if (answer === guessVal)
          GuessResult.GameFinished(GameResult.Won)
        else if (gamePlayState.attemptsLeft == 0)
          GuessResult.GameFinished(GameResult.Lost(answer))
        else
          GuessResult.AttemptsAvailable

      for {
        gamePlayState <- Stateful.get
        answer <- Ask.ask
        _ <- Stateful.set(gamePlayState.addGuess(guessVal))
      } yield evalGuessResult(gamePlayState, answer)
    }
  }
}
