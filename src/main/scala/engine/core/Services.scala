package engine.core

import engine.service.core.{GameContext, GameService, GameSettings, GameTerminal}

// TODO Частичное совпадение по типам с GameTerminal
// TODO Подумать как и использовать в качестве GuessResult конкретный фиксированный тип
// TODO Тут у меня фиксированный GuessResult. Подумать и перейти на TF (или что-то ещё — параметр B как внизу)
trait Services[F[_], A, B] {
  type Guess = A
  type GuessResult = B
  type Settings



  def gameSettings: GameSettings[F, Settings]
  // def gameSession: GameSession[F, Settings, Guess]
  def gameService: GameService[F, Settings, GameContext[Guess], Guess, GuessResult]
  def terminal: GameTerminal[F, Guess, GuessResult]
}