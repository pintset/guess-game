package engine.service.feedback

import engine.service.core.GamePlay.GamePlayState

// F[_] – это предполагаемый эффект. Его может не быть вообще
// A – это тип Guess, B – это тип GuessFeedback
// TODO Попробовать сделать как выше — зависимый тип. Пока пусть отдельно
trait GuessAnalyzer[G, FB] {
  def analyze(guess: G, answer: G, gamePlayState: GamePlayState[G]): FB
}