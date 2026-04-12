package client.service

import cats.{Eq, Id}
import cats.data._
import cats.implicits.catsSyntaxEq
import client.model.domain.GuessResult.GameFinished
import client.model.domain.{GameStatus, GuessAnalyzer, GuessFeedback, GuessResult}
import client.service.GamePlayService.{GamePlayOp, GamePlayState}

trait GamePlayService[F[_], A] {
  def guess(guessVal: A): F[GuessResult]
}

object GamePlayService {
  // G is fixed (Guess), A is Any – any type
  //type GamePlayOp[G, A] = State[GamePlayState[G], A]
  // type GamePlayInOp[A] = GamePlayOp[Int, A]

  // A – Guess Type
  // B – выходной тип любой
  type GamePlayOp[A, B] = State[GamePlayState[A], B]

  // GamePlayService должен модифицировать вот этот стейт
  case class GamePlayState[A](attemptsLeft: Int, guesses: List[A], answer: A) {
    def addGuess(guess: A): GamePlayState[A] =
      copy(attemptsLeft = attemptsLeft - 1, guesses = guess :: guesses)
  }
}

// TODO. Вынести логику отдельно. AI подсказал интересный подход
// TODO. Rename: StepResult

object Test {
//  def guess(guessVal: Int)(implicit guessEq: Eq[Int], analyzer: GuessAnalyzer[Id, Int, GuessFeedback]): GamePlayOp[Int, GuessResult] =
//    State { gamePlay =>
//      val gameResult =
//        if (gamePlay.answer === guessVal) // Eq instance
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

//  // A – Guess Type
//  // B – Guess FeedbackType
//  def guessGeneric[A, B](guessVal: A)(implicit guessEq: Eq[A], analyzer: GuessAnalyzer[Id, A, B]): GamePlayOp[B, GuessResult] =
//    State { gamePlay =>
//      val gameResult =
//        if (gamePlay.answer === guessVal) // Eq instance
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

//  // A – Guess Type
//  // B – Guess FeedbackType
//  def guessGeneric[A, B](guessVal: A)(implicit guessEq: Eq[A], analyzer: GuessAnalyzer[Id, A, B]): GamePlayOp[A, GuessResult] =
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

  // TODO Нужно судя по всему записывать сеттинги в стейт

  def guessGeneric[A](guessVal: A)(implicit guessEq: Eq[A], analyzer: GuessAnalyzer[A]): GamePlayOp[A, GuessResult] =
    State { gamePlay =>
      val gameResult =
        if (gamePlay.answer === guessVal)
          GuessResult.GameFinished(GameStatus.Won)
        else if (gamePlay.attemptsLeft == 0) {
          GuessResult.GameFinished(GameStatus.Lost(gamePlay.answer))
        } else {
          val feedback = analyzer.analyze(guessVal, gamePlay.answer)
          GuessResult.AttemptsAvailable(feedback)
        }

      (gamePlay.addGuess(guessVal), gameResult)
    }
}

//trait GenericGamePlayService[A] extends GamePlayService[GamePlayOp[A, *]] {
//  override def guess(guessVal: A): GamePlayOp[A, GuessResult] =
//    State { gamePlay =>
//      val gameResult =
//        if (gamePlay.answer == number) // Eq instance
//          GuessResult.GameFinished(GameStatus.Won)
//        else if (gamePlay.attemptsLeft == 0) {
//          GuessResult.GameFinished(GameStatus.Lost(gamePlay.answer))
//        } else {
//          val feedback =
//            if (gamePlay.answer < number) GuessFeedback.Lower
//            else GuessFeedback.Greater
//          GuessResult.AttemptsAvailable(feedback)
//        }
//
//      (gamePlay.addGuess(number), gameResult)
//    }
//}
//

//trait LiveGamePlayService[A] extends GamePlayService[State[GamePlayState[A], *], A] {
//  implicit val guessEq: Eq[A]
//  implicit val analyzer: GuessAnalyzer[A]
//
//  override def guess(guessVal: A): State[GamePlayState[A], GuessResult] = {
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
//
////  override def guess(number: Int): GamePlayOp[GuessResult] =
////    State { gamePlay =>
////      val gameResult =
////        if (gamePlay.answer == number)
////          GuessResult.GameFinished(GameStatus.Won)
////        else if (gamePlay.attemptsLeft == 0) {
////          GuessResult.GameFinished(GameStatus.Lost(gamePlay.answer))
////        } else {
////          val feedback =
////            if (gamePlay.answer < number) GuessFeedback.Lower
////            else GuessFeedback.Greater
////          GuessResult.AttemptsAvailable(feedback)
////        }
////
////      (gamePlay.addGuess(number), gameResult)
////    }
//}

class LiveGamePlayService[A: Eq](implicit analyzer: GuessAnalyzer[A]) extends GamePlayService[State[GamePlayState[A], *], A] {
  override def guess(guessVal: A): State[GamePlayState[A], GuessResult] = {
    State { gamePlay =>
      val gameResult =
        if (gamePlay.answer === guessVal)
          GuessResult.GameFinished(GameStatus.Won)
        else if (gamePlay.attemptsLeft == 0) {
          GuessResult.GameFinished(GameStatus.Lost(gamePlay.answer))
        } else {
          val feedback = analyzer.analyze(guessVal, gamePlay.answer)
          GuessResult.AttemptsAvailable(feedback)
        }

      (gamePlay.addGuess(guessVal), gameResult)
    }
  }

  //  override def guess(number: Int): GamePlayOp[GuessResult] =
  //    State { gamePlay =>
  //      val gameResult =
  //        if (gamePlay.answer == number)
  //          GuessResult.GameFinished(GameStatus.Won)
  //        else if (gamePlay.attemptsLeft == 0) {
  //          GuessResult.GameFinished(GameStatus.Lost(gamePlay.answer))
  //        } else {
  //          val feedback =
  //            if (gamePlay.answer < number) GuessFeedback.Lower
  //            else GuessFeedback.Greater
  //          GuessResult.AttemptsAvailable(feedback)
  //        }
  //
  //      (gamePlay.addGuess(number), gameResult)
  //    }
}