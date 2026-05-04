package game.number.standalone.service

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
  // По сути от чего угодно что можн8о сравнить на больше меньше
  def make: GuessAnalyzer[Int, GuessNumberGameFeedback] = new GuessAnalyzer[Int, GuessNumberGameFeedback] {
    override def analyze(guess: Guess, answer: Guess): Feedback =
      if (answer < guess) GuessNumberGameFeedback.Lower
      else GuessNumberGameFeedback.Greater
  }
}