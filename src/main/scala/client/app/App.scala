package client.app

import client.app.Configuration.{Guess, MyComposedF}
import engine.core.GameEngine
import engine.core.domain.GuessResult

object App {
  def run(): MyComposedF[GuessResult[Guess]] = {
    GameEngine.program[MyComposedF, Configuration.Guess]
  }
}