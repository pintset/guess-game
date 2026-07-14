package game.number.standalone.service

import engine.service.core.GamePlay.GamePlayState
import engine.service.core.{GamePlay, GameStatus}
import game.number.standalone.model.domain.GuessNumberGameFeedback
import engine.service.feedback.GuessAnalyzer


object NumberGameGuessAnalyzer {
//    // Это alias. Чтобы удобнее указать тип для имплисита intGuessAnalyzer
//    type Aux[A, R] = GuessAnalyzer[A] { type Feedback = R }
//
//    implicit val intGuessAnalyzer: Aux[Int, GuessFeedback] = new GuessAnalyzer[Int] {
//      override type Feedback = GuessFeedback
//
//      override def analyze(guess: Int, answer: Int): GuessFeedback =
//        if (answer < guess) GuessFeedback.Lower
//        else GuessFeedback.Greater
//    }

  // Конкретная реализация. Зависит от Int
  // Хотя может просто зависеть от больше меньше, не обязательно от Int
  // По сути от чего угодно что можно сравнить на больше меньше
  def make: GuessAnalyzer[Int,  GamePlayState[Int], Option[GuessNumberGameFeedback]] = new GuessAnalyzer[Int, GamePlayState[Int], Option[GuessNumberGameFeedback]] {
//    override def analyze(guess: Int, answer: Int, guessResult: R): Option[GuessNumberGameFeedback] = {
//      if (gameStatus.gameIsFinished(guessResult))
//        None
//      else {
//        val result =
//          if (answer < guess) GuessNumberGameFeedback.Lower
//          else GuessNumberGameFeedback.Greater
//
//        Some(result)
//      }
//    }

    override def analyze(guess: Int, answer: Int, gamePlayState: GamePlayState[Int]): Option[GuessNumberGameFeedback] =
      if (gamePlayState.attemptsLeft < 0 || answer == guess)
        None
      else {
        val feedback =
          if (guess < answer) GuessNumberGameFeedback.Lower
          else GuessNumberGameFeedback.Greater

        Some(feedback)
      }
  }
}