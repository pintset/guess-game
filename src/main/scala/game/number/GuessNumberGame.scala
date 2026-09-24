package game.number

import cats.effect.std.{Console, Random}
import cats.effect.{Async, Resource, Sync, std}
import cats.implicits.{catsSyntaxFlatMapOps, catsSyntaxMonad, toFlatMapOps, toFunctorOps}
import engine.core.services
import engine.core.domain.result.GuessResult
import engine.core.domain.result.GuessResult._
import engine.core.programs.GuessGame
import engine.core.services.GameSettings
import engine.feedback.domain.result.GuessResultWithFeedback
import engine.feedback.services.FeedbackGameService
import game.common.GameType
import game.common.distributed.client.{HttpClientGameService, RemoteGameServiceDto}
import game.common.distributed.client.HttpGuessGameApp.HttpGuessGameAppOps
import game.common.distributed.codecs.{FeedbackDto, GuessResultDto}
import game.common.distributed.server.Server
import game.common.distributed.server.service.ServerDomainToDtoGameService
import game.number.apps.distributed.server.ServerApp
import game.number.common.{GameShowInstances, Validations}
import domain.{Guess, GuessNumberGameFeedback, GuessNumberGameSettings}
import engine.core.domain.GameConfig
import engine.core.effects.Terminal
import game.number.apps.distributed.game_specific_codecs.GuessNumberGameSettingsDto
import game.number.services.{NumberGameGuessAnalyzer, NumberGameGuessParser, NumberGameSecretGenerator}
import org.http4s.server.Server

object Type {
  object Common {
    type Domain[C[_[_], _, _, _], F[_]] = GameType.Domain[C, F, GuessNumberGameSettings, Guess, Option[GuessNumberGameFeedback]]
    type Dto[C[_[_], _, _, _], F[_]] = GameType.Dto[C, F, GuessNumberGameSettingsDto, Int, Option[GuessNumberGameFeedback]]
  }

  object Service {
    type Domain[F[_]] = Common.Domain[services.GameService, F]
    type Dto[F[_]] = Common.Dto[services.GameService, F]
  }

  type App[F[_]] = Common.Domain[GuessGame, F]
  type HttpApp[F[_]] = Common.Domain[GameType.HttpGuessGame, F]
}

object GuessNumberGame {
  object Console {
    def settings[F[_]: Sync: Terminal]: GameSettings[F, GuessNumberGameSettings] = new GameSettings[F, GuessNumberGameSettings] {
      import GuessNumberGameSettings._

      def getSettings: F[GuessNumberGameSettings] = {
        def getNumber(numberType: String, default: Int, min: Int, max: Int): F[Int] = {
          def parseNumber(s: String): Either[String, Int] = {
            val trimmedS = s.trim
            if (trimmedS.isEmpty) Right(default)
            else Validations.int(trimmedS).flatMap(Validations.intIsInsideBounds(min, max))
          }

          val readNumber: F[Either[String, Int]] = for {
            _ <- Terminal[F].print(s"Enter $numberType number from $min to $max (press ENTER for default: $default): ")
            s <- Terminal[F].readLine.map(_.trim)
          } yield parseNumber(s)

          readNumber
            .flatTap {
              case Left(err) => Terminal[F].printLine(err)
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
    def app[F[_]: Async: Terminal]: F[Type.App[F]] = {
      import GameShowInstances._

      GuessNumberGame.serviceF.map { service =>
        GuessGame.mkConsoleGame[F](
          service,
          settings,
          NumberGameGuessParser.make[F]
        )
      }
    }

    // Нужны фиксированные типы, к сожалению. Потому что всё полностью получается дженерик. Сервис
    // получается дженерик, и следовательно зацепиться вообще не за что.
    // TODO Что ещё можно сделать? Можно сделать зависимость от RemoteClient, и передавать его.
    // Тогда можно будет передавать любой клиент, и на его основе будет работать сразу вся программа.
    def httpClientApp[F[_]: Async: Terminal]: Resource[F, Type.HttpApp[F]] = {
      import GameShowInstances._
      import game.common.distributed.codecs._
      import game.number.apps.distributed.game_specific_codecs._

      val serviceResource: Resource[F, Type.Service.Dto[F]] =
        HttpClientGameService.make

      serviceResource.map { serviceDto =>
        import game.number.apps.distributed.game_specific_domain_codecs._
        import game.common.distributed.ResultCodecs._

        GuessGame.mkConsoleGame[F](
          RemoteGameServiceDto.make(serviceDto),
          settings,
          NumberGameGuessParser.make[F]
        ).asInstanceOf[Type.HttpApp[F]]
      }
    }

    def httpServerApp[F[_]: Async]: Resource[F, Server] =
      Resource.eval(serviceWithValidationF[F]) >>= { service =>
        import game.number.apps.distributed.game_specific_codecs._

        // TODO Refactor?
        Server.programResource(service)
      }

//    def distributedApp[F[_]: Async: Console] =
//      httpServerApp[F].flatMap { serverRes =>
//        serverRes.use { _ =>
//          httpClientApp[F].use { client => client.runWithRecovery }
//        }
//      }

    def distributedApp[F[_]: Async: Terminal]: Resource[F, Unit] =
      httpServerApp[F].flatMap { _ =>
        httpClientApp[F].evalMap { client => client.runWithRecovery }
      }
  }

  // TODO GenConcurrent vs Concurrent (Concurrent and Sync? => Async)
  // Вот эта сущность самая основная. Это и есть игра.
  def serviceF[F[_]: Async]: F[Type.Service.Domain[F]] = {
    implicit val gameConfig: GameConfig[GuessNumberGameSettings] = _.maxNumberOfAttempts

    Random.scalaUtilRandom[F].map { implicit random =>
      FeedbackGameService.make[F](
        NumberGameSecretGenerator.make[F],
        NumberGameGuessAnalyzer.default
      )
    }
  }

  def serviceWithValidationF[F[_]: Async]: F[Type.Service.Dto[F]] =
    serviceF[F].map { service =>
      import game.number.apps.distributed.game_specific_domain_codecs._
      import game.common.distributed.ResultCodecs._

      ServerDomainToDtoGameService.make(service)
    }
}