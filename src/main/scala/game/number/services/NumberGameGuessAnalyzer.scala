package game.number.services

import engine.core.services.GamePlay.GamePlayState
import game.number.domain.{Guess, NumberGameFeedback}

// Feedback Result
object NumberGameGuessAnalyzer {
  def default(guess: Guess, secret: Guess, view: GamePlayState[Guess]): Option[NumberGameFeedback] =
    if (view.attemptsLeft <= 0 || secret == guess) // В данном случае должно быть 0, почему? Потому что я на последнюю попытку ответ не даю! На последнюю отвечает базовый GuessAnalyzer
      None                                         // Возможно, это можно как-то подрефакторить и сделать понятнее.
    else {
      val feedback =
        if (guess.value < secret.value) NumberGameFeedback.Lower
        else NumberGameFeedback.Greater

      Some(feedback)
    }
}