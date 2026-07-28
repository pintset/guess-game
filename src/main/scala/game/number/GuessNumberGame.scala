package game.number

import cats.effect.std.Console
import cats.effect.{Async, Concurrent, Sync, std}
import cats.implicits.{toFlatMapOps, toFunctorOps}
import engine.core.{ConsoleHost, GuessGameApp}
import engine.core.domain.GuessResult._
import engine.service.core.{GameSettings, GameTerminal}
import game.number.standalone.app.Configuration.{DefaultGameService, GameConfig}
import game.number.standalone.app.config.GameShowInstances
import game.number.standalone.model.domain.GuessNumberGameSettings
import game.number.standalone.service.{NumberGameGuessAnalyzer, NumberGameSecretGenerator}

// Может просто GuessNumber.Console.settings? А потом Worlde.Console.settings?
object GuessNumberGame {
  object Console {
    // TODO Add values parsers
    def settings[F[_]: Sync: std.Console]: GameSettings[F, GuessNumberGameSettings] = new GameSettings[F, GuessNumberGameSettings] {
      def getSettings: F[GuessNumberGameSettings] =
        for {
          _ <- std.Console[F].print("Enter min number: ")
          minNumber <- std.Console[F].readLine.map(_.toInt)

          _ <- std.Console[F].print("Enter max number: ")
          maxNumber <- std.Console[F].readLine.map(_.toInt)
        } yield GuessNumberGameSettings(minNumber, maxNumber)
    }

    // GuessGameApp – это ConsoleHost. Он использует Terminal. Настройки, тоже
    // конкретная часть этого терминала
    // Но должно быть как — сначала создаётся Host, на основе сервиса
    // А потом, к примеру, run принимает терминала и настроек
    // У меня сервис фактически (ну ещё и настройки для типа S)
    // являются теми типами, которые определяют типа для терминала, или для всего приложения.
    // Как вариант, как и раньше, остаётся только отдавать хост. Ещё вариант, это сделать
    // другой терминал, который будет работать с другими типами
    def app[F[_]: Async: Console] = {
      import GameShowInstances._

      ConsoleHost.make[F](
        GuessNumberGame.service,
        settings,
        _.toInt
      )
    }
  }

  // TODO GenConcurrent vs Concurrent (Concurrent and Sync? => Async)
  // Вот эта сущность самая основная. Это и есть игра.
  def service[F[_]: Async] = {
    implicit val gameConfig: GameConfig[GuessNumberGameSettings] = _.maxNumberOfAttempts

    DefaultGameService.make[F](
      NumberGameSecretGenerator.make[F],
      NumberGameGuessAnalyzer.make
    )
  }
}