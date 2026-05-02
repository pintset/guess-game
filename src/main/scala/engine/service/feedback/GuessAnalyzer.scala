package engine.service.feedback

// F[_] – это предполагаемый эффект. Его может не быть вообще
// A – это тип Guess, B – это тип GuessFeedback
// TODO Попробовать сделать как выше — зависимый тип. Пока пусть отдельно
trait GuessAnalyzer[A, B] {
  type Guess = A
  type Feedback = B

  def analyze(guess: Guess, answer: Guess): Feedback
}