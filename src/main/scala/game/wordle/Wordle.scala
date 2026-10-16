package game.wordle

import cats.{Applicative, ApplicativeThrow, Monad}
import cats.effect.{Async, Resource, Sync}
import cats.effect.std.Random
import cats.implicits.{catsSyntaxApplicativeId, catsSyntaxFlatMapOps, toFunctorOps}
import engine.core.services
import engine.core.domain.GameConfig
import engine.core.effects.Terminal
import engine.core.programs.GuessGame
import engine.core.services.GameSettings
import engine.feedback.services.FeedbackGameService
import fs2.io.file.{Files, Path}
import game.common.GameType
import game.common.distributed.client.HttpGuessGameApp.HttpGuessGameAppOps
import game.common.distributed.client.services.{DomainClientGameService, HttpClientGameService}
import game.common.distributed.server.Server
import game.common.distributed.server.services.DtoServerGameService
import game.wordle.Type.HttpApp
import game.wordle.common
import game.wordle.distributed.dto.WordleSettingsDto
import game.wordle.domain.{Guess, WordleSettings, WordleSettingsParser}
import game.wordle.services.{SupportedLanguages, ValidationParamsService, WordleGuessAnalyzer, WordleGuessParser, WordleSecretGenerator, Words}
import org.http4s.{HttpRoutes, Uri}
import org.http4s.server.Server
import cats.implicits._
import engine.feedback.domain.result
import game.common.distributed.codecs.circe
import game.common.distributed.services.GameServiceCodec
import game.common.distributed.services.TypeConversionGameServiceDecorator.GameServiceOps
import game.wordle.distributed.client.services.HttpClient
import game.wordle.distributed.server.{WordleRoutes, WordleRoutesValidationParams}
import org.http4s.ember.client.EmberClientBuilder

import scala.util.control.NoStackTrace

object Type {
  object Common {
    // type Domain[C[_[_], _, _, _], F[_]] = GameType.Domain[C, F, WordleSettings, Guess, List[String]]
    type Domain[C[_[_], _, _, _], F[_]] = GameType.Domain[C, F, WordleSettings, Guess, List[String]]
    // type Dto[C[_[_], _, _, _], F[_]] = GameType.Dto[C, F, WordleSettingsDto, String, List[String]]
    type Dto[C[_[_], _, _, _], F[_]] = GameType.Dto[C, F, WordleSettingsDto, String, List[String]]
  }

  object Service {
    type Domain[F[_]] = Common.Domain[services.GameService, F]
    type Dto[F[_]] = Common.Dto[services.GameService, F]
  }

  type App[F[_]] = Common.Domain[GuessGame, F]
  type HttpApp[F[_]] = Common.Domain[GameType.HttpGuessGame, F]
}

object Wordle {
  object Console {
    case object FailedToFindWordBanks extends NoStackTrace

    // TODO Add number of attempts
    // TODO In case language is single make it default and skip language selection prompt
    def settings[F[_]: Sync: Files: Terminal](languages: SupportedLanguages[F]): GameSettings[F, WordleSettings] =
      new GameSettings[F, WordleSettings] {
        def getSettings: F[WordleSettings] =
          for {
            supportedLanguages <- languages.getSupportedLanguages
            _ <- ApplicativeThrow[F].raiseWhen(supportedLanguages.isEmpty)(FailedToFindWordBanks)

            language <-
              (Terminal[F].print(s"Please choose the word language (${supportedLanguages.mkString(", ")}): ") >> Terminal[F].readLine)
                .iterateUntil(lang => supportedLanguages.contains(lang))
          } yield WordleSettings(language)
      }

    // WordleGuessParser
    def app[F[_]: Async: Terminal]: F[Type.App[F]] = {
      import game.wordle.common.GuessResultShowInstances._

      val supportedLanguages = SupportedLanguages.server[F]
      val paramsService = ValidationParamsService.server[F]

      Wordle.service.map { service =>
        GuessGame.mkConsoleGame[F](
          service,
          settings(supportedLanguages),
          WordleGuessParser.make[F](paramsService)
        )
      }
    }
  }

  object Http {
    def clientApp[F[_]: Async: Terminal](uri: Uri): Resource[F, Type.HttpApp[F]] = {
      import game.wordle.common.GuessResultShowInstances._
      import game.common.distributed.codecs.circe._
      import game.wordle.distributed.codecs.circe._

      val serviceResource: Resource[F, Type.Service.Dto[F]] =
        HttpClientGameService.make(uri)

      val paramsServiceResource: Resource[F, (SupportedLanguages[F], ValidationParamsService[F])] =
        EmberClientBuilder.default[F].build.map { client =>
          val httpClient = HttpClient.make(client, uri)

          val languages = SupportedLanguages.client(httpClient)
          val params = ValidationParamsService.client(httpClient)
          (languages, params)
        }

      serviceResource.flatMap { serviceDto =>
        paramsServiceResource.map { case (languages, params) =>
          import game.wordle.distributed.codecs.unsafeEncoders._
          import game.common.distributed.codecs.ResultCodecs._

          val service: Type.Service.Domain[F] =
            serviceDto.mapTypes(DomainClientGameService.Codec.make)

          GuessGame.mkConsoleGame[F](
            service,
            Console.settings(languages),
            WordleGuessParser.make[F](params)
          ).asInstanceOf[Type.HttpApp[F]]
        }
      }
    }

    def serverApp[F[_]: Async](uri: Uri): Resource[F, Server] = {
      val languages = SupportedLanguages.server
      val paramsService = ValidationParamsService.server

      Resource.eval(dtoService[F](languages, paramsService)) >>= { service =>
        import game.wordle.distributed.codecs.circe._

        val routesF: F[HttpRoutes[F]] =
          languages.getSupportedLanguages.map(
            languages => WordleRoutes.make[F](languages) <+> WordleRoutesValidationParams.make(paramsService)
          )

        Resource.eval(routesF).flatMap(routes => Server.make(uri, service, routes))
      }
    }

    // TODO uri as settings?
    def distributedApp[F[_]: Async: Terminal](uri: Uri): Resource[F, Unit] =
      serverApp[F](uri).flatMap { _ =>
        clientApp[F](uri).evalMap { client: HttpApp[F] => client.runWithRecovery }
      }
  }

  def service[F[_]: Sync: Files]: F[Type.Service.Domain[F]] = {
    implicit val gameConfig: GameConfig[WordleSettings] = _.maxNumberOfAttempts

    Random.scalaUtilRandom[F].map { implicit random =>
      FeedbackGameService.make[F](
        WordleSecretGenerator.make[F],
        WordleGuessAnalyzer.default
      )
    }
  }

  def dtoService[F[_]: Async](languages: SupportedLanguages[F], validationParamsService: ValidationParamsService[F]): F[Type.Service.Dto[F]] = {
    import game.wordle.distributed.codecs.safeEncoders

    safeEncoders.settingsToDomainEncoder[F](languages).flatMap { implicit settingsEncoder =>
      implicit val guessEncoder = safeEncoders.guessToDomainSafeEncoder(validationParamsService)
      import game.wordle.distributed.codecs.unsafeEncoders._
      import game.common.distributed.codecs.ResultCodecs._

      service[F].map { service => service.mapTypes(DtoServerGameService.Codec.make) }
    }
  }
}