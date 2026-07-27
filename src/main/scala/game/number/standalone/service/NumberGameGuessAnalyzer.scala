package game.number.standalone.service

import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core.GamePlay.GamePlayState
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
  def make: GuessAnalyzer[Int, GamePlayState[Int], Option[GuessNumberGameFeedback]] = new GuessAnalyzer[Int, GamePlayState[Int],  Option[GuessNumberGameFeedback]] {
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

    def analyze(guess: Int, secret: Int, view: GamePlayState[Int]): Option[GuessNumberGameFeedback] =
      if (view.attemptsLeft <= 0 || secret == guess) // В данном случае должно быть 0, почему? Потому что я на последнюю попытку ответ не даю! На последнюю отвечает базовый GuessAnalyzer
        None                                         // Возможно, это можно как-то подрефакторить и сделать понятнее.
      else {
        val feedback =
          if (guess < secret) GuessNumberGameFeedback.Lower
          else GuessNumberGameFeedback.Greater

        Some(feedback)
      }
  }
}

object GuessResultWithFeedbackAnalyzer {
  def make[G, R, FB, V](baseGuessAnalyzer: GuessAnalyzer[G, V, R], feedbackGuessAnalyzer: GuessAnalyzer[G, V, FB]) = new GuessAnalyzer[G, V, GuessResultWithFeedback[R, FB]] {
    def analyze(guess: G, secret: G, view: V): GuessResultWithFeedback[R, FB] = {
      val guessResult = baseGuessAnalyzer.analyze(guess, secret, view)
      val feedback = feedbackGuessAnalyzer.analyze(guess, secret, view)
      GuessResultWithFeedback(guessResult, feedback)
    }
  }
}