package engine.service.core

import cats._
import cats.effect.Ref
import cats.implicits._
import cats.mtl._
import engine.core.domain.{GameResult, GuessResult}
import engine.core.syntax.GuessResultOps
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core.GamePlay.{GamePlayState, GamePlayWithView}
import engine.service.feedback.GuessAnalyzer

// TODO данному сервису, через имплиститы, можено присоединить gameLoop
// И добавить функцию play. Получится условно:
// val game = createGame(gameSettings)
// val gameResult = game.play() (play запускает этот самый gameLoop)
trait GamePlay[F[_], G, R] {
  def makeGuess(guess: G): F[R]
}

trait GameView[F[_], V] {
  def view: F[V]
}

// Реализация GamePlay здесь будет СЕРВЕРНАЯ. Но указания на этого никакого не будет. Это будет
// как-бы обычная реализация. Просто потом сделаем сверху клиент-серверный слой. Тоже общий.
object GamePlay {
  // User Story (Program)
  def playGame[F[_]: Monad, G, R: GameStatus](game: GamePlay[F, G, R], terminal: GameTerminal[F, G, R]): F[R] =
    terminal.getNextGuess
      .flatMap(game.makeGuess)
      .flatTap(terminal.showGuessResult)
      .iterateUntil(_.gameIsFinished)

  implicit class GamePlayOps[F[_]: Monad, G, R: GameStatus, S](val game: GamePlay[F, G, R]) {
    def play(terminal: GameTerminal[F, G, R]): F[R] =
      playGame(game, terminal)
  }

  // TODO attemptsLeft as setting
  // Серверный GamePlayState.
  case class GamePlayState[A](attemptsLeft: Int, guesses: List[A]) {
    def addGuess(guess: A): GamePlayState[A] =
      // Number of attempts 5 - 1. Так проверка идет после первого хода
      // Т.е. получается что как минимум одна попытка сделать один ход всегда существует
      // Тут в итоге потребуются сеттинги
      copy(attemptsLeft = attemptsLeft - 1, guesses = guess :: guesses)
  }

  object GamePlayState {
    def initial[A](numberOfAttempts: Int) = GamePlayState[A](numberOfAttempts - 1, List.empty)
  }

  type GamePlayWithView[F[_], G, R, V] = GamePlay[F, G, R] with GameView[F, V]
}

// TODO Может даже это лучше сделать программой, но пока пусть так
// Я ведь тут все параметры передаю. Тут — чистая статика. Чистая статическая функция, без стейта. Которой ничего не нужно.
object DefaultGuessGameAnalyzer {
  def make[G](implicit eqG: Eq[G]): GuessAnalyzer[G, GamePlayState[G], GuessResult[G]] = new GuessAnalyzer[G, GamePlayState[G],  GuessResult[G]] {
    def analyze(guess: G, secret: G, view: GamePlayState[G]): GuessResult[G] =
      if (secret === guess)
        GuessResult.GameFinished(GameResult.Won)
      else if (view.attemptsLeft == 0)
        GuessResult.GameFinished(GameResult.Lost(secret))
      else
        GuessResult.AttemptsAvailable
  }

//  final class PartiallyApplied(val dummy: Boolean = true) extends AnyVal {
//    def apply[G: Eq]: GuessAnalyzer[G, GuessResult[G], GamePlayState[G]] = new GuessAnalyzer[G, GuessResult[G], GamePlayState[G]] {
//      def analyze(guess: G, secret: G, view: GamePlayState[G]): GuessResult[G] =
//        if (secret === guess)
//          GuessResult.GameFinished(GameResult.Won)
//        else if (view.attemptsLeft == 0)
//          GuessResult.GameFinished(GameResult.Lost(secret))
//        else
//          GuessResult.AttemptsAvailable
//    }
//  }
//
//  def make = new PartiallyApplied()

  ////////

//  final class PartiallyApplied(val dummy: Boolean = true) extends AnyVal {
//    def apply[G: Eq]: GuessAnalyzer[G, GuessResult[G], GamePlayState[G]] = new GuessAnalyzer[G, GuessResult[G], GamePlayState[G]] {
//      def analyze(guess: G, secret: G, view: GamePlayState[G]): GuessResult[G] =
//        if (secret === guess)
//          GuessResult.GameFinished(GameResult.Won)
//        else if (view.attemptsLeft == 0)
//          GuessResult.GameFinished(GameResult.Lost(secret))
//        else
//          GuessResult.AttemptsAvailable
//    }
//  }
//
//  def make = new PartiallyApplied()

  ////

//  def apply[G: Eq]: GuessAnalyzer[G, GuessResult[G], GamePlayState[G]] = new GuessAnalyzer[G, GuessResult[G], GamePlayState[G]] {
//    def analyze(guess: G, secret: G, view: GamePlayState[G]): GuessResult[G] =
//      if (secret === guess)
//        GuessResult.GameFinished(GameResult.Won)
//      else if (view.attemptsLeft == 0)
//        GuessResult.GameFinished(GameResult.Lost(secret))
//      else
//        GuessResult.AttemptsAvailable
//  }
}

object DefaultGamePlay {
  // TODO Check Ref combinators
  // TODO. Rename: StepResult ???
  // TODO Think about moving out business logic. Формально, как я понимаю, интепретатор внутри себя может использвоать другую прорграмму
  // Скорее всего это не возброняется. Но программа не может использовать интерпретатор
  // Ещё вариант, это действительно, написать алгебру вокруг Ref – вокруг геймплей стейт.
  // И сделать две алгебры — одна, которая занимается чтением, а другая, которая записью и чтением. В таком случае,
  // если я передам Ref извне, я дам возможность вносить изменения, в любых местах. А если я верну доступ на чтение, из GamePlay, тогда не внесу.
  // Как можно это преодолеть? Количество попыток оставить в качестве филда отдельного, и историю тоже. Т.е. заменить View на пару отдельных филдов.
  // Проблема в том, что эти поля не всегда нужны. Скажем в случае distributed клиента. Ему не нужна история ни ходов, ни количество попыток.
  def make[F[_]: FlatMap: Ref.Make, G, R](secret: G, numberOfAttempts: Int, guessAnalyzer: GuessAnalyzer[G, GamePlayState[G], R]): F[GamePlay[F, G, R]] =
    Ref.of[F, GamePlayState[G]](GamePlayState.initial(numberOfAttempts)).map { ref =>
      new GamePlay[F, G, R] {
        def makeGuess(guess: G): F[R] = {
          ref.modify { state =>
            // TODO Specific order required? Think about this
            val result = guessAnalyzer.analyze(guess, secret, state)
            val updatedState = state.addGuess(guess)
            (updatedState, result)
          }
        }
      }
    }

//  final class PartiallyApplied[F[_]](val dummy: Boolean = true) extends AnyVal {
//    def apply[G, R](secret: G, numberOfAttempts: Int, guessAnalyzer: GuessAnalyzer[G, GamePlayState[G], R])(implicit FM: FlatMap[F], RM: Ref.Make[F]) =
//      Ref.of[F, GamePlayState[G]](GamePlayState.initial(numberOfAttempts)).map { ref =>
//        new GamePlay[F, G, R] {
//          def makeGuess(guess: G): F[R] = {
//            ref.modify { state =>
//              // TODO Specific order required? Think about this
//              val result = guessAnalyzer.analyze(guess, secret, state)
//              val updatedState = state.addGuess(guess)
//              (updatedState, result)
//            }
//          }
//        }
//      }
//  }
//
//  def make[F[_]] = new PartiallyApplied[F]
}

//object DefaultGamePlayWithFeedbackFactory {
//  def make[F[_]: Monad, G, R, V, FB](
//    gamePlayWithViewFactory: GamePlayWithViewFactory[F, G, R, V],
//    guessAnalyzer: GuessAnalyzer[G, V, FB]
//  ): GamePlayFactory[F, G, GuessResultWithFeedback[R, FB]] =
//    secret =>
//      gamePlayWithViewFactory.buildGamePlay(secret).map { baseGamePlay =>
//        guess =>
//          for {
//            guessResult <- baseGamePlay.makeGuess(guess)
//            state <- baseGamePlay.view // Read-only. Can be modified only by original GamePlay
//          } yield GuessResultWithFeedback(guessResult, guessAnalyzer.analyze(guess, secret, state))
//      }
//
//  //    final class PartiallyApplied[F[_]](val dummy: Boolean = true) extends AnyVal {
//  //      def apply[G, R, V, FB](
//  //        guessAnalyzer: GuessAnalyzer[G, V, FB],
//  //        gamePlayFactory: GamePlayFactory[F, G, R, V]
//  //      )(implicit M: Monad[F]): GamePlayFactory[F, G, GuessResultWithFeedback[R, FB], V] =
//  //        secret =>
//  //          gamePlayFactory.buildGamePlay(secret).map { baseGamePlay =>
//  //            new GamePlay[F, G, GuessResultWithFeedback[R, FB], V] {
//  //              def makeGuess(guess: G): F[GuessResultWithFeedback[R, FB]] =
//  //                for {
//  //                  guessResult <- baseGamePlay.makeGuess(guess)
//  //                  state <- baseGamePlay.view // Read-only. Can be modified only by original GamePlay
//  //                } yield GuessResultWithFeedback(guessResult, guessAnalyzer.analyze(guess, secret, state))
//  //
//  //              def view: F[V] =
//  //                baseGamePlay.view
//  //            }
//  //      }
//  //    }
//  //
//  //    def make[F[_]] = new PartiallyApplied[F]
//}

//object DefaultGamePlayWithFeedback {
//  // TODO Check Ref combinators
//  // TODO. Rename: StepResult ???
//  // TODO Think about moving out business logic. Формально, как я понимаю, интепретатор внутри себя может использвоать другую прорграмму
//  // Скорее всего это не возброняется. Но программа не может использовать интерпретатор
//  def make[F[_]: FlatMap, G, R, V, FB](
//    gamePlayWithView: GamePlayWithView[F, G, R, V],
//    guessAnalyzer: GuessAnalyzer[G, V, FB],
//    secret: G
//  ) = new GamePlay[F, G, GuessResultWithFeedback[R, FB]] {
//    def makeGuess(guess: G): F[GuessResultWithFeedback[R, FB]] = {
//      for {
//        guessResult <- gamePlayWithView.makeGuess(guess)
//        state <- gamePlayWithView.view // Read-only. Can be modified only by original GamePlay
//      } yield GuessResultWithFeedback(guessResult, guessAnalyzer.analyze(guess, secret, state))
//    }
//  }
//}