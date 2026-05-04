package game.number.standalone.app

import Configuration.{Guess, MyComposedF}
import engine.core.GameEngine
import engine.core.domain.GuessResult

object App {
  def run(): MyComposedF[GuessResult[Guess]] = {
    GameEngine.program[MyComposedF, Configuration.Guess]
  }
}