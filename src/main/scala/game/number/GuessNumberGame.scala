package game.number

import cats.Functor
import cats.effect.implicits.{genSpawnOps, genSpawnOps_, monadCancelOps_}
import cats.effect.std.Console
import cats.effect.{Async, Resource, Spawn, Sync, std}
import cats.implicits.{catsSyntaxApplicativeId, toFlatMapOps, toFunctorOps}
import engine.core.{ConsoleHost, GuessGameApp, domain}
import engine.core.domain.GuessResult
import engine.core.domain.GuessResult._
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core.{DefaultGameService, GameConfig, GameService, GameSettings}
import game.number.distributed.client.HttpClientGameService2
import game.number.distributed.server.ServerApp
import game.number.standalone.app.config.GameShowInstances
import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
import game.number.standalone.service.{NumberGameGuessAnalyzer, NumberGameSecretGenerator}
import io.circe.{Decoder, Encoder}
import org.http4s.server.Server

// Может просто GuessNumber.Console.settings? А потом Worlde.Console.settings?

trait GuessGameProtocol {
  type Settings
  type Guess
  type Result
}

object GuessNumberGame {
  object Console {
    // TODO Add values parsers
    def settings[F[_]: Sync: std.Console] = new GameSettings[F, GuessNumberGameSettings] {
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

    type DefaultGameProtocol[S, G, FB] = GuessGameProtocol {
      type Settings = S
      type Guess = G
      type Result = GuessResultWithFeedback[GuessResult[G], FB]
    }

    type NumberGameProtocol = DefaultGameProtocol[GuessNumberGameSettings, Int, Option[GuessNumberGameFeedback]]

    // Нужны фиксированные типы, к сожалению. Потому что всё полностью получается дженерик. Сервис
    // получается дженерик, и следовательно зацепиться вообще не за что.
    // TODO Что ещё можно сделать? Можно сделать зависимость от RemoteClient, и передавать его.
    // Тогда можно будет передавать любой клиент, и на его основе будет работать сразу вся программа.
    def httpClientApp[F[_]: Async: Console] = {
      import io.circe.generic.auto._
      import GameShowInstances._

      HttpClientGameService2.make[F, NumberGameProtocol].map { service =>
        ConsoleHost.make[F](
          service,
          settings,
          _.toInt
        )
      }
    }

    def httpServerApp[F[_]: Async]: F[Resource[F, Server]] = {
      import io.circe.generic.auto._
      ServerApp.programResouce(service[F])
    }

//    def distributedApp[F[_]: Async: Console] =
//      for {
//        serverRes <- httpServerApp[F]
//        _ <- serverRes.use { _ =>
//          httpClientApp[F].use { client => client.run }
//        }
//      } yield ()

    def distributedApp[F[_]: Async: Console] =
      httpServerApp[F].flatMap { serverRes =>
        serverRes.use { _ =>
          httpClientApp[F].use { client => client.run }
        }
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