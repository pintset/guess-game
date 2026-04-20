package client.app

import client.model.domain.GuessResult
import client.service.{GameService, GameSettingsProvider, GameTerminal}

trait Services[F[_], A, B] {
  type GameSettings = A
  type Guess = B

  def gameSettingsProvider: GameSettingsProvider[F, GameSettings]
  def gameService: GameService[F, GameSettings, Guess]
  def gameTerminal: GameTerminal[F, Guess, GuessResult[Guess]]
}