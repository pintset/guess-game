package client.service

import client.model.domain.GuessFeedback

// F[_] – это предполагаемый эффект. Его может не быть вообще
// A – это тип Guess, B – это тип GuessFeedback
// TODO Попробовать сделать как выше — зависимый тип. Пока пусть отдельно
trait GuessAnalyzer[A, B] {
  type Guess = A
  type Feedback = B

  def analyze(guess: Guess, answer: Guess): Feedback
}

  object GuessAnalyzer {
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
    def apply: GuessAnalyzer[Int, GuessFeedback] = new GuessAnalyzer[Int, GuessFeedback] {
      override def analyze(guess: Guess, answer: Guess): Feedback =
        if (answer < guess) GuessFeedback.Lower
        else GuessFeedback.Greater
    }
  }