package game.wordle.standalone.app

object App {
  def run() =
    Configuration.appF.flatMap(_.run)
}
