package game.wordly.standalone.app

object App {
  def run() =
    Configuration.appF.flatMap(_.run)
}
