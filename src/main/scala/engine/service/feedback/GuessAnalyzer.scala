package engine.service.feedback

// F[_] – это предполагаемый эффект. Его может не быть вообще
// A – это тип Guess, B – это тип GuessFeedback
// TODO Попробовать сделать как выше — зависимый тип. Пока пусть отдельно
trait GuessAnalyzer[G, R, FB] {
  def analyze(guess: G, answer: G, guessResult: R): Option[FB]
}