package client.service

import cats._
import cats.implicits._
import cats.effect._
import cats.effect.implicits._
import cats.data._
import cats.implicits.catsSyntaxEq
import cats.mtl.Stateful
import client.model.domain.GuessResult.GameFinished
import client.model.domain.{GameStatus, GuessAnalyzer, GuessFeedback, GuessResult}
import client.service.GamePlayService.{GamePlayOp, GamePlayState}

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

  // A – Guess Type
  // B – выходной тип любой
  type GamePlayOp[A, B] = State[GamePlayState[A], B]

  // GamePlayService должен модифицировать вот этот стейт
  // TODO attemptsLeft setting
  case class GamePlayState[A](attemptsLeft: Int, guesses: List[A], answer: A) {
    def addGuess(guess: A): GamePlayState[A] =
      copy(attemptsLeft = attemptsLeft - 1, guesses = guess :: guesses)
  }
}

// TODO. Вынести логику отдельно. AI подсказал интересный подход
// TODO. Rename: StepResult
// Тут логика для любой игры общая. Частное вынесено в GuessAnalyzer и Eq
//class LiveGamePlayService[A: Eq](implicit analyzer: GuessAnalyzer[A]) extends GamePlayService[GamePlayOp[A, *], A] {
//  override def guess(guessVal: A): GamePlayOp[A, GuessResult] = {
//    State { gamePlay =>
//      val gameResult =
//        if (gamePlay.answer === guessVal)
//          GuessResult.GameFinished(GameStatus.Won)
//        else if (gamePlay.attemptsLeft == 0) {
//          GuessResult.GameFinished(GameStatus.Lost(gamePlay.answer))
//        } else {
//          val feedback = analyzer.analyze(guessVal, gamePlay.answer)
//          GuessResult.AttemptsAvailable(feedback)
//        }
//
//      (gamePlay.addGuess(guessVal), gameResult)
//    }
//  }
//}

// TODO Тут доступны всякие inspect и прочее. Подумай чтобы использовать
// Скорее всего нужно мержить вместе Stateful-ы. Вряд-ли они так просто заработают
// Т.е. это должен быть такой интересный F, который смоежт отработать и внутри GuessFeedbackProvider[F

// Плохо, если честно, что тут торчит Feedback, который, по сути, должен быть внутренним типом
// Он устанавливается стейтом, нигде не читается, и всё ещё торчит тут. Хотя данный сервис от него не зависим
class LiveGamePlayService[F[_]: Monad, A: Eq, Feedback](implicit F: Stateful[F, GamePlayState[A]], feedbackProvider: GuessFeedbackProvider[F, A, Feedback]) extends GamePlayService[F, A] {
  // override def guess(guessVal: Guess): GamePlayOp[A, GuessResult[Guess]] = {
  override def guess(guessVal: Guess): F[GuessResult[Guess]] = {
    def evalGuessResult(gamePlay: GamePlayState[A]): GuessResult[A] =
      if (gamePlay.answer === guessVal)
        GuessResult.GameFinished(GameStatus.Won)
      else if (gamePlay.attemptsLeft == 0)
        GuessResult.GameFinished(GameStatus.Lost(gamePlay.answer))
      else
        GuessResult.AttemptsAvailable

    for {
      gamePlay <- F.get
      guessResult = evalGuessResult(gamePlay)
      _ <- F.set(gamePlay.addGuess(guessVal))
      // TODO Эта строчка может идти вообще отдельным сервисом (как декоратор)
      // Она базируется на guessResult
      // Т.е. вместо FeedbakProvider, или в дополнение к нему, можно написать декоратор
      // этой реализации. И аналайзер тоже тогда отсюда уйдет. Он нужен
      // только для feedback
      _ <- if (guessResult == GuessResult.AttemptsAvailable) {
             // TODO Эта штука чем-то напоминает Order, или Eq кстати говоря. Тоже выдаёт больше меньше, но для
             // внутреннего использования. И равно тоже выдаёт.
             feedbackProvider.setFeedback(guessVal, gamePlay.answer)
      } else
             Monad[F].unit
    } yield guessResult
  }
}