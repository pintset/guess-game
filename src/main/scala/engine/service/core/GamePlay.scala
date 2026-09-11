package engine.service.core

import cats._
import cats.effect.Ref
import cats.implicits._
import engine.core.domain.{GameResult, GuessResult}
import engine.service.core.GamePlay.GamePlayState

trait GamePlay[F[_], G, R] {
  def makeGuess(guess: G): F[R]
}

object GamePlay {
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
      guess => {
        ref.modify { state =>
          // TODO Specific order required? Think about this
          val result = guessAnalyzer.analyze(guess, secret, state)
          val updatedState = state.addGuess(guess)
          (updatedState, result)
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