package client.service

import cats._
import cats.implicits._
import cats.effect._
import cats.effect.implicits._
import cats.data._
import cats.implicits.catsSyntaxEq
import cats.mtl.{Ask, Stateful}
import client.app.Configuration.Feedback
import client.model.domain.GuessResult.GameFinished
import client.model.domain.{GameStatus, GuessFeedback, GuessResult}
import client.service.GamePlayService.{ServerGamePlayState, HasAnswer}

// TODO данному сервису, через имплиститы, можено присоединить gameLoop
// И добавить функцию play. Получится условно:
// val game = createGame(gameSettings)
// val gameResult = game.play() (play запускает этот самый gameLoop)
trait GamePlayService[F[_], A] {
  type Guess = A
  def guess(guessVal: Guess): F[GuessResult[Guess]]
}

object GamePlayService {
  // G is fixed (Guess), A is Any – any type
  //type GamePlayOp[G, A] = State[GamePlayState[G], A]
  // type GamePlayInOp[A] = GamePlayOp[Int, A]

//  // A – Guess Type
//  // B – выходной тип любой
//  type GamePlayOp[A, B] = State[GamePlayState[A], B]
//
//  // GamePlayService должен модифицировать вот этот стейт
//  // TODO attemptsLeft setting

  // Общий GamePlayState по идее общий не нужен. Это состояние конкретной фиксированной реализации
  // На данный момент не вижу необходимости держать два таких стейта (для клиента и сервера)
  case class ServerGamePlayState[A](attemptsLeft: Int, guesses: List[A]) {
    def addGuess(guess: A): ServerGamePlayState[A] =
      // Number of attempts 5 - 1. Так проверка идет после первого хода
      // Т.е. получается что как минимум одна попытка сделать один ход всегда существует
      // Тут в итоге потребуются сеттинги
      copy(attemptsLeft = attemptsLeft - 1, guesses = guess :: guesses)
  }

  object ServerGamePlayState {
    def initial[A] = ServerGamePlayState[A](4, List.empty)
  }

  type HasAnswer[F[_], Guess] = Ask[F, Guess]
}

// TODO Тут доступны всякие inspect и прочее. Подумай чтобы использовать
// TODO. Rename: StepResult ???
class ServerGamePlayService[F[_]: FlatMap: HasAnswer[*[_], A]: Stateful[*[_], ServerGamePlayState[A]], A: Eq] extends GamePlayService[F, A] {
  override def guess(guessVal: Guess): F[GuessResult[Guess]] = {
    def evalGuessResult(gamePlay: ServerGamePlayState[A], answer: Guess): GuessResult[A] =
      if (answer === guessVal)
        GuessResult.GameFinished(GameStatus.Won)
      else if (gamePlay.attemptsLeft == 0)
        GuessResult.GameFinished(GameStatus.Lost(answer))
      else
        GuessResult.AttemptsAvailable

    for {
      gamePlay <- Stateful.get
      answer <- Ask.ask
      _ <- Stateful.set(gamePlay.addGuess(guessVal))
    } yield evalGuessResult(gamePlay, answer)
  }
}

class GamePlayServiceWithFeedback[F[_]: Monad, A](val gamePlayService: GamePlayService[F, A], feedbackProvider: GuessFeedbackProvider[F, A]) extends GamePlayService[F, A] {
  override def guess(guessVal: Guess): F[GuessResult[Guess]] =
    gamePlayService.guess(guessVal)
      .flatTap { guessResult =>
        if (guessResult == GuessResult.AttemptsAvailable)
          // TODO Эта штука чем-то напоминает Order, или Eq кстати говоря. Тоже выдаёт больше меньше, но для
          // внутреннего использования. И равно тоже выдаёт.
          feedbackProvider.setFeedback(guessVal)
        else
          Monad[F].unit
      }
}