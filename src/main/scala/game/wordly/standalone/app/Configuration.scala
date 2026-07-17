package game.wordly.standalone.app

import cats.effect.IO
import game.number.standalone.app.Configuration.ConsoleApp
import game.wordly.standalone.service.{WordlyGameGuessAnalyzer, WordlyGameSecretGenerator, Words}

object Configuration {
  import GameShowInstances._

  val appF =
    Words.make[IO].map { words =>
      ConsoleApp.make[IO](
        WordlyGameSecretGenerator.make(words),
        WordlyGameGuessAnalyzer.make,
        identity
      )
    }
}
