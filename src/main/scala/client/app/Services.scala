package client.app

import client.model.domain.GuessResult
import client.service.{GameSession, GameSettingsProvider, GameTerminal}

trait Services[F[_], A] {
  type Guess = A
  type Settings

  def gameSettingsProvider: GameSettingsProvider[F, Settings]
  def gameSession: GameSession[F, Settings, Guess]
  def terminal: GameTerminal[F, Guess, GuessResult]
}