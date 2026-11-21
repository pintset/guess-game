package game.number

import cats.Applicative
import cats.effect.std.{Console, Random}
import cats.effect.{Async, Resource, Sync}
import cats.implicits.{catsSyntaxApplicativeId, catsSyntaxFlatMapOps, catsSyntaxMonad, toFlatMapOps, toFunctorOps}
import engine.core.services
import engine.core.domain.result.GuessResult._
import engine.core.programs.GuessGame
import engine.core.services.GameSettings
import engine.feedback.services.FeedbackGameService
import game.common.GameType
import game.common.distributed.client.common.RemoteClient.RemoteGuessGameAppOps
import game.common.distributed.server.Server
import game.number.common.{GuessResultShowInstances, Validations}
import domain.{Guess, NumberGameFeedback, NumberGameSettings}
import engine.core.domain.GameConfig
import engine.core.effects.Terminal
import game.common.distributed.client.common.services.DomainClientGameService
import game.common.distributed.client.http.HttpClient
import game.common.distributed.client.http.services.HttpClientGameService
import game.common.distributed.client.ws.services.WsClientGameService
import game.common.distributed.server.services.DtoServerGameService
import game.common.distributed.services.TypeConversionGameServiceDecorator.GameServiceOps
import game.number.distributed.dto.NumberGameSettingsDto
import game.number.services.{NumberGameGuessAnalyzer, NumberGameGuessParser, NumberGameSecretGenerator}
import org.http4s.Uri
import org.http4s.server.Server

object Type {
  object Common {
    type Domain[C[_[_], _, _, _], F[_]] = GameType.Domain[C, F, NumberGameSettings, Guess, Option[NumberGameFeedback]]
    type Dto[C[_[_], _, _, _], F[_]] = GameType.Dto[C, F, NumberGameSettingsDto, Int, Option[NumberGameFeedback]]
  }

  object Service {
    type Domain[F[_]] = Common.Domain[services.GameService, F]
    type Dto[F[_]] = Common.Dto[services.GameService, F]
  }

  type App[F[_]] = Common.Domain[GuessGame, F]
  type HttpApp[F[_]] = Common.Domain[GameType.RemoteGuessGame, F]
}

// Rename: NumberGame => GuessNumber
object NumberGame {
  object Console {
    def settings[F[_]: Sync : Terminal]: GameSettings[F, NumberGameSettings] =
      new GameSettings[F, NumberGameSettings] {
        def getSettings: F[NumberGameSettings] = {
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

            if (min == max)
              Terminal[F].printLine(s"Max number is $max").as(max)
            else
              readNumber
                .flatTap {
                  case Left(err) => Terminal[F].printLine(err)
                  case _ => Applicative[F].unit
                }
                .iterateUntil(_.isRight)
                .map(_.toOption.get)
          }

          import NumberGameSettings._
          for {
            minNumber <- getNumber("min", DefaultMin, DefaultMin, DefaultMin + MinDistance)
            maxNumber <- getNumber("max", DefaultMax, minNumber + MinDistance, DefaultMax)
          } yield NumberGameSettings.unsafe(minNumber, maxNumber, MaxNumberOfAttempts)
        }
      }

    def app[F[_]: Async : Terminal]: F[Type.App[F]] = {
      import GuessResultShowInstances._

      NumberGame.service.map { service =>
        GuessGame.mkConsoleGame[F](
          service,
          settings,
          s => NumberGameGuessParser.make[F](s).pure[F]
        )
      }
    }
  }

  object Http {
    def clientApp[F[_]: Async: Terminal](uri: Uri): Resource[F, Type.HttpApp[F]] = {
      import GuessResultShowInstances._
      import game.common.distributed.codecs.circe._
      import game.number.distributed.codecs.circe._
      import game.number.distributed.codecs.dto._
      import game.common.distributed.codecs.ResultEncoders._

      HttpClient.mkEmberClient(uri).map { client =>
        val serviceDto: Type.Service.Dto[F] =
          HttpClientGameService.make(client)

        val service: Type.Service.Domain[F] =
          serviceDto.mapTypes(DomainClientGameService.Codec.make)

        GuessGame.mkConsoleGame[F](
          service,
          Console.settings,
          (s: NumberGameSettings) => NumberGameGuessParser.make[F](s).pure[F]
        ).asInstanceOf[Type.HttpApp[F]]
      }
    }

    def serverApp[F[_]: Async](uri: Uri): Resource[F, Server] =
      Resource.eval(dtoService[F]) >>= { service =>
        import game.number.distributed.codecs.circe._

        Server.make(uri, service)
      }

    // TODO uri as settings?
    def distributedApp[F[_]: Async: Terminal](uri: Uri): Resource[F, Unit] =
      serverApp[F](uri).flatMap { _ =>
        clientApp[F](uri).evalMap { client => client.runWithRecovery }
      }
  }

  object Ws {
    def clientApp[F[_]: Async: Console: Terminal](uri: Uri): Resource[F, Type.HttpApp[F]] = {
      import GuessResultShowInstances._
      import game.common.distributed.codecs.circe._
      import game.number.distributed.codecs.circe._
      import game.number.distributed.codecs.dto._
      import game.common.distributed.codecs.ResultEncoders._

//      WsClient.make(uri).flatMap { client =>
//        val serviceDto: Resource[F, Type.Service.Dto[F]] =
//          WsClientGameService.make(uri)
//
//        val service: Resource[F, Type.Service.Domain[F]] =
//          serviceDto.map(_.mapTypes(DomainClientGameService.Codec.make))
//
//        val httpApp: Resource[F, Type.HttpApp[F]] =
//          service.map { service =>
//            GuessGame.mkConsoleGame[F](
//              service,
//              Console.settings,
//              (s: NumberGameSettings) => NumberGameGuessParser.make[F](s).pure[F]
//            ).asInstanceOf[Type.HttpApp[F]]
//        }
//
//        httpApp
//      }

      val serviceDto: Resource[F, Type.Service.Dto[F]] =
        WsClientGameService.make(uri)

      serviceDto.map { serviceDto =>
        val service: Type.Service.Domain[F] =
          serviceDto.mapTypes(DomainClientGameService.Codec.make)

        val httpApp =
          GuessGame.mkConsoleGame[F](
            service,
            Console.settings,
            (s: NumberGameSettings) => NumberGameGuessParser.make[F](s).pure[F]
          ).asInstanceOf[Type.HttpApp[F]]

        httpApp
      }
    }

    def serverApp[F[_]: Async](uri: Uri): Resource[F, Server] =
      Resource.eval(dtoService[F]) >>= { service =>
        import game.number.distributed.codecs.circe._

        Server.make(uri, service)
      }

    // TODO uri as settings?
    // TODO Remove Console
    def distributedApp[F[_]: Async: Console: Terminal](uri: Uri): Resource[F, Unit] =
      serverApp[F](uri).flatMap { _ =>
        clientApp[F](uri.copy(scheme = Some(Uri.Scheme.unsafeFromString("ws"))))
          .evalMap { client => client.runWithRecovery }
      }
  }

  def service[F[_]: Sync]: F[Type.Service.Domain[F]] = {
    implicit val gameConfig: GameConfig[NumberGameSettings] = _.maxNumberOfAttempts

    Random.scalaUtilRandom[F].map { implicit random =>
      FeedbackGameService.make[F](
        NumberGameSecretGenerator.make[F],
        NumberGameGuessAnalyzer.default
      )
    }
  }

  def dtoService[F[_]: Async]: F[Type.Service.Dto[F]] =
    service[F].map { service =>
      import game.number.distributed.codecs.dto._
      import game.common.distributed.codecs.ResultEncoders._

      service.mapTypes(DtoServerGameService.Codec.make)
    }
}