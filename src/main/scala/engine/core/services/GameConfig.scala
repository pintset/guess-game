package engine.core.services

trait GameConfig[S] {
  def maxAttempts(settings: S): Int
}

object GameConfig {
  def apply[S: GameConfig]: GameConfig[S] = implicitly
}