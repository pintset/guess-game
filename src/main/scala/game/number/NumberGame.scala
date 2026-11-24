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
import game.common.distributed.client.common.RemoteClient.{RemoteGuessGameAppOps, RemoteGuessGameAppResourceOps}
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
import NumberGame.Console.NumberGameAppOps
import game.number.Type.RemoteApp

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
  type RemoteApp[F[_]] = Common.Domain[GameType.RemoteGuessGame, F]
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

    implicit class NumberGameAppOps[F[_], S, G, R](val service: Type.Service.Domain[F]) extends AnyVal {
      import GuessResultShowInstances._

      def toGuessGameApp(implicit S: Sync[F], T: Terminal[F]): Type.App[F] =
        GuessGame.mkConsoleGame[F](
          service,
          settings,
          s => NumberGameGuessParser.make[F](s).pure[F]
        )
    }

    def app[F[_]: Async: Terminal]: F[Type.App[F]] =
      NumberGame.service.map(_.toGuessGameApp)
  }

  object Remote {
    def clientApp[F[_]: Sync: Terminal](serviceDto: Type.Service.Dto[F]): RemoteApp[F] = {
      import game.number.distributed.codecs.dto._
      import game.common.distributed.codecs.ResultEncoders._

      val service: Type.Service.Domain[F] =
        serviceDto.mapTypes(DomainClientGameService.Codec.make)

      service.toGuessGameApp.asInstanceOf[Type.RemoteApp[F]]
    }

    def serverApp[F[_]: Async](uri: Uri): Resource[F, Server] =
      Resource.eval(dtoService[F]) >>= { service =>
        import game.number.distributed.codecs.circe._

        Server.make(uri, service)
      }

    // TODO uri as settings?
    // TODO Remove Console
    def distributedApp[F[_]: Async: Console: Terminal](uri: Uri, clientApp: Uri => Resource[F, Type.RemoteApp[F]]): Resource[F, Unit] =
      serverApp[F](uri).flatMap { _ =>
        // clientApp(uri).evalMap { client => client.runWithRecovery }
        clientApp(uri).runWithRecovery
      }
  }

  object Http {
    def clientApp[F[_]: Async: Terminal](uri: Uri): Resource[F, Type.RemoteApp[F]] = {
      import game.common.distributed.codecs.circe._
      import game.number.distributed.codecs.circe._

      HttpClient.mkEmberClient(uri).map { client =>
        val serviceDto: Type.Service.Dto[F] =
          HttpClientGameService.make(client)

        Remote.clientApp(serviceDto)
      }
    }

    // TODO uri as settings?
    def distributedApp[F[_]: Async: Console: Terminal](uri: Uri): Resource[F, Unit] =
      Remote.distributedApp(uri, clientApp[F])
  }

  object Ws {
    def clientApp[F[_]: Async: Console: Terminal](uri: Uri): Resource[F, Type.RemoteApp[F]] = {
      import game.common.distributed.codecs.circe._
      import game.number.distributed.codecs.circe._

      val serviceDto: Resource[F, Type.Service.Dto[F]] =
        WsClientGameService.make(uri.copy(scheme = Some(Uri.Scheme.unsafeFromString("ws"))))

      serviceDto.map(Remote.clientApp[F])
    }

    def distributedApp[F[_]: Async: Console: Terminal](uri: Uri): Resource[F, Unit] =
      Remote.distributedApp(uri, clientApp[F])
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