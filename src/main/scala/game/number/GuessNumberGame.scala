package game.number

import cats.Functor
import cats.effect.implicits.{genSpawnOps, genSpawnOps_, monadCancelOps_}
import cats.effect.std.{Console, Random}
import cats.effect.{Async, Resource, Spawn, Sync, std}
import cats.implicits.{catsSyntaxApplicativeId, catsSyntaxFlatMapOps, catsSyntaxMonad, toFlatMapOps, toFunctorOps}
import engine.core.{ConsoleHost, GuessGameApp, domain}
import engine.core.domain.GuessResult
import engine.core.domain.GuessResult._
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core.{DefaultGameService, GameConfig, GameService, GameSettings, GuessParser}
import game.number.distributed.client.GuessGameApp.GuessGameAppOps
import game.number.distributed.client.{ClientGuessGameApi, HttpClientGameService, RemoteGameServiceDto, RemoteGameServiceDto2}
import game.number.distributed.codecs.GuessResultDto
import game.number.distributed.game_specific_codecs.GuessNumberGameSettingsDto
import game.number.distributed.server.ServerApp
import game.number.distributed.server.service.ServerGameService
import game.number.standalone.app.config.GameShowInstances
import game.number.standalone.common.Validations
import game.number.standalone.model.domain.{Guess, GuessNumberGameFeedback, GuessNumberGameSettings, GuessParser}
import game.number.standalone.service.{NumberGameGuessAnalyzer, NumberGameSecretGenerator}
import io.circe.{Decoder, Encoder}
import org.http4s.server.Server

// Может просто GuessNumber.Console.settings? А потом Worlde.Console.settings?

trait GuessGameProtocol {
  type Settings
  type Guess
  type Result
}

object GuessGameProtocol {
  type Aux[S, G, R] = GuessGameProtocol {
    type Settings = S
    type Guess    = G
    type Result   = R
  }
}

object GuessNumberGame {
  object Console {
    def settings[F[_]: Sync: std.Console] = new GameSettings[F, GuessNumberGameSettings] {
      import GuessNumberGameSettings._

      def getSettings: F[GuessNumberGameSettings] = {
        def getNumber(numberType: String, default: Int, min: Int, max: Int): F[Int] = {
          def parseNumber(s: String): Either[String, Int] = {
            val trimmedS = s.trim
            if (trimmedS.isEmpty) Right(default)
            else Validations.int(trimmedS).flatMap(Validations.intIsInsideBounds(min, max))
          }

          val readNumber: F[Either[String, Int]] = for {
            _ <- std.Console[F].print(s"Enter $numberType number from $min to $max (press ENTER for default: $default): ")
            s <- std.Console[F].readLine.map(_.trim)
          } yield parseNumber(s)

          readNumber
            .flatTap {
              case Left(err) => std.Console[F].println(err)
              case _ => Sync[F].unit
            }
            .iterateUntil(_.isRight)
            .map(_.toOption.get)
        }

        for {
          minNumber <- getNumber("min", DefaultMin, DefaultMin, DefaultMin + MinDistance)
          maxNumber <- getNumber("max", DefaultMax, minNumber + MinDistance, DefaultMax)
        } yield GuessNumberGameSettings.unsafe(minNumber, maxNumber, MaxNumberOfAttempts)
      }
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

      GuessNumberGame.serviceF.map { service =>
        ConsoleHost.make[F](
          service,
          settings,
          GuessParser.make[F]
        )
      }
    }

    type DefaultGameProtocol[S, G, FB] = GuessGameProtocol {
      type Settings = S
      type Guess = G
      type Result = GuessResultWithFeedback[GuessResult[G], FB]
    }

    type NumberGameProtocol = DefaultGameProtocol[GuessNumberGameSettings, Guess, Option[GuessNumberGameFeedback]]

    type DtoGameProtocol[S, G, FB] = GuessGameProtocol {
      type Settings = S
      type Guess = G
      type Result = GuessResultWithFeedback[GuessResultDto[G], FB]
    }

    type NumberGameProtocolDto = DtoGameProtocol[GuessNumberGameSettingsDto, Int, Option[GuessNumberGameFeedback]]

//    type DtoGameProtocol[S, G, FB] = GuessGameProtocol.Aux[S, G, GuessResultWithFeedback[GuessResultDto[G], FB]]
//
//    type NumberGameProtocolDto = DtoGameProtocol[GuessNumberGameSettingsDto, Int, Option[GuessNumberGameFeedback]]

    // Нужны фиксированные типы, к сожалению. Потому что всё полностью получается дженерик. Сервис
    // получается дженерик, и следовательно зацепиться вообще не за что.
    // TODO Что ещё можно сделать? Можно сделать зависимость от RemoteClient, и передавать его.
    // Тогда можно будет передавать любой клиент, и на его основе будет работать сразу вся программа.
    def httpClientApp[F[_]: Async: Console] = {
      import GameShowInstances._
      import game.number.distributed.codecs._
      import game.number.distributed.game_specific_codecs._

      HttpClientGameService.make[F, NumberGameProtocolDto].map { serviceDto =>
        import game.number.distributed.game_specific_domain_codecs._

        ConsoleHost.make[F](
          RemoteGameServiceDto.make(serviceDto),
          settings,
          GuessParser.make[F]
        )
      }
    }

//    object NumberGameProtocolDto extends GuessGameProtocol {
//      type Settings = GuessNumberGameSettingsDto
//      type Guess    = Int
//      type Result   = GuessResultWithFeedback[GuessResultDto[Int], Option[GuessNumberGameFeedback]]
//    }
//
//    def httpClientApp[F[_]: Async: Console] = {
//      // import io.circe.generic.auto._
//      import GameShowInstances._
//      import game.number.distributed.codecs._
//      import game.number.distributed.game_specific_codecs._
//      import game.number.distributed.domain_codecs._
//      import game.number.distributed.game_specific_domain_codecs._
//
////      implicit val numberGameProtocolDtoInstance =
////        new GuessGameProtocol.Aux[GuessNumberGameSettingsDto, Int, GuessResultWithFeedback[GuessResultDto[Int], Option[GuessNumberGameFeedback]]]
//
////      implicit val numberGameProtocolDtoInstance: GuessGameProtocol.Aux[
////        GuessNumberGameSettingsDto,
////        Int,
////        GuessResultWithFeedback[GuessResultDto[Int], Option[GuessNumberGameFeedback]]
////      ] = new GuessGameProtocol {
////        type Settings = GuessNumberGameSettingsDto
////        type Guess    = Int
////        type Result   = GuessResultWithFeedback[GuessResultDto[Int], Option[GuessNumberGameFeedback]]
////      }
//
//      val numberGameProtocolDtoInstance: GuessGameProtocol.Aux[
//        GuessNumberGameSettingsDto,
//        Int,
//        GuessResultWithFeedback[GuessResultDto[Int], Option[GuessNumberGameFeedback]]
//      ] = NumberGameProtocolDto
//
//      HttpClientGameService.make(numberGameProtocolDtoInstance).map { serviceDto =>
//        ConsoleHost.make[F](
//          RemoteGameServiceDto.make(serviceDto),
//          settings,
//          GuessParser.make[F]
//        )
//      }
//    }

    def httpServerApp[F[_]: Async] =
      Resource.eval(serviceWithValidationF[F]) >>= { service =>
        import game.number.distributed.game_specific_codecs._

        ServerApp.programResource(service)
      }

//    def distributedApp[F[_]: Async: Console] =
//      httpServerApp[F].flatMap { serverRes =>
//        serverRes.use { _ =>
//          httpClientApp[F].use { client => client.runWithRecovery }
//        }
//      }

    def distributedApp[F[_]: Async: Console] =
      httpServerApp[F].flatMap { _ =>
        httpClientApp[F].evalMap { client => client.runWithRecovery }
      }
  }

  // TODO GenConcurrent vs Concurrent (Concurrent and Sync? => Async)
  // Вот эта сущность самая основная. Это и есть игра.
  def serviceF[F[_]: Async] = {
    implicit val gameConfig: GameConfig[GuessNumberGameSettings] = _.maxNumberOfAttempts

    Random.scalaUtilRandom[F].map { implicit random =>
      DefaultGameService.make[F](
        NumberGameSecretGenerator.make[F],
        NumberGameGuessAnalyzer.make
      )
    }
  }

  def serviceWithValidationF[F[_]: Async] = {
    serviceF[F].map { service =>
      // import game.number.distributed.domain_codecs._
      import game.number.distributed.game_specific_domain_codecs._

      ServerGameService.make(service)
    }
  }
}