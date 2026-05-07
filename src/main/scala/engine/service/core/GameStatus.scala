package engine.service.core

// TODO Попробуй перейти на фиксированный GuessResult
// TODO Т.е. попробуй убрать A и этот трейт целиком
trait GameStatus[GuessResult] {
  def gameIsFinished(guessResult: GuessResult): Boolean
}