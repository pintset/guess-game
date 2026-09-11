package game.number.standalone.service

import engine.service.core.GamePlay.GamePlayState
import engine.service.core.GuessAnalyzer
import game.number.standalone.model.domain.{Guess, GuessNumberGameFeedback}

// Feedback Result
object NumberGameGuessAnalyzer {
  def make: GuessAnalyzer[Guess, GamePlayState[Guess], Option[GuessNumberGameFeedback]] = new GuessAnalyzer[Guess, GamePlayState[Guess],  Option[GuessNumberGameFeedback]] {
    def analyze(guess: Guess, secret: Guess, view: GamePlayState[Guess]): Option[GuessNumberGameFeedback] =
      if (view.attemptsLeft <= 0 || secret == guess) // В данном случае должно быть 0, почему? Потому что я на последнюю попытку ответ не даю! На последнюю отвечает базовый GuessAnalyzer
        None                                         // Возможно, это можно как-то подрефакторить и сделать понятнее.
      else {
        val feedback =
          if (guess.value < secret.value) GuessNumberGameFeedback.Lower
          else GuessNumberGameFeedback.Greater

        Some(feedback)
      }
  }
}