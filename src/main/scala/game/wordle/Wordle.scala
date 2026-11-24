package game.wordle

import cats.ApplicativeThrow
import cats.effect.{Async, Resource, Sync}
import cats.effect.std.{Console, Random}
import cats.implicits.{catsSyntaxApplicativeId, catsSyntaxFlatMapOps, toFunctorOps}
import engine.core.services
import engine.core.domain.GameConfig
import engine.core.effects.Terminal
import engine.core.programs.GuessGame
import engine.core.services.GameSettings
import engine.feedback.services.FeedbackGameService
import fs2.io.file.Files
import game.common.GameType
import game.common.distributed.client.common.RemoteClient.{RemoteGuessGameAppOps, RemoteGuessGameAppResourceOps}
import game.common.distributed.server.Server
import game.wordle.distributed.dto.WordleSettingsDto
import game.wordle.domain.{Guess, WordleSettings}
import game.wordle.services.{SupportedLanguages, WordPropertiesService, WordleGuessAnalyzer, WordleGuessParser, WordleSecretGenerator}
import org.http4s.{HttpRoutes, Uri}
import org.http4s.server.Server
import cats.implicits._
import game.common.distributed.client.common.services.DomainClientGameService
import game.common.distributed.client.http.HttpClient
import game.common.distributed.client.http.services.HttpClientGameService
import game.common.distributed.server.services.DtoServerGameService
import game.common.distributed.services.TypeConversionGameServiceDecorator.GameServiceOps
import game.wordle.distributed.client.services.{HttpClientSupportedLanguages, HttpClientWordPropertiesService}
import game.wordle.distributed.server.WordleRoutes

import scala.util.control.NoStackTrace
import Wordle.Console.WordleAppOps
import engine.feedback.domain.result.GuessResultWithFeedback
import game.common.distributed.client.ws.WsClient
import game.common.distributed.client.ws.services.WsClientGameService

object Type {
  object Common {
    type Domain[C[_[_], _, _, _], F[_]] = GameType.Domain[C, F, WordleSettings, Guess, List[String]]
    type Dto[C[_[_], _, _, _], F[_]] = GameType.Dto[C, F, WordleSettingsDto, String, List[String]]
  }

  object Service {
    type Domain[F[_]] = Common.Domain[services.GameService, F]
    type Dto[F[_]] = Common.Dto[services.GameService, F]
  }

  type App[F[_]] = Common.Domain[GuessGame, F]
  type RemoteApp[F[_]] = Common.Domain[GameType.RemoteGuessGame, F]
}

object Wordle {
  object Console {
    case object FailedToFindWordBanks extends NoStackTrace

    def settings[F[_]: Sync: Terminal](languages: SupportedLanguages[F]): GameSettings[F, WordleSettings] =
      new GameSettings[F, WordleSettings] {
        def getSettings: F[WordleSettings] =
          for {
            supportedLanguages <- languages.getSupportedLanguages
            _ <- ApplicativeThrow[F].raiseWhen(supportedLanguages.isEmpty)(FailedToFindWordBanks)

            language <-
              if (supportedLanguages.size == 1) supportedLanguages.head.pure[F]
              else {
                val prompt = s"Please choose the word language (${supportedLanguages.mkString(", ")}): "
                (Terminal[F].print(prompt) >> Terminal[F].readLine)
                  .map(_.trim.toLowerCase)
                  .iterateUntil(lang => supportedLanguages.contains(lang))
              }
          } yield WordleSettings(language)
      }

    implicit class WordleAppOps[F[_], S, G, R](val service: Type.Service.Domain[F]) extends AnyVal {
      import game.wordle.common.GuessResultShowInstances._

      def toGuessGameApp(
        supportedLanguages: SupportedLanguages[F],
        wordProperties: WordPropertiesService[F]
      )(implicit A: Async[F], T: Terminal[F]): Type.App[F] =
        GuessGame.mkConsoleGame[F](
          service,
          settings(supportedLanguages),
          WordleGuessParser.make[F](wordProperties)
        )
    }

    // WordleGuessParser
    def app[F[_]: Async: Terminal]: F[Type.App[F]] = {
      val supportedLanguages = SupportedLanguages.make[F]
      val wordProperties = WordPropertiesService.make[F]

      Wordle.service
        .map(_.toGuessGameApp(supportedLanguages, wordProperties))
    }
  }

  object Remote {
    def clientApp[F[_]: Async: Terminal](
      languages: SupportedLanguages[F],
      wordProperties: WordPropertiesService[F],
      serviceDto: Type.Service.Dto[F]
    ): Type.RemoteApp[F] = {
      import game.wordle.distributed.codecs.unsafeEncoders._
      import game.common.distributed.codecs.ResultEncoders._

      val service: Type.Service.Domain[F] =
        serviceDto.mapTypes(DomainClientGameService.Codec.make)

      service.toGuessGameApp(languages, wordProperties).asInstanceOf[Type.RemoteApp[F]]
    }

    def serverApp[F[_]: Async](uri: Uri): Resource[F, Server] = {
      val languages = SupportedLanguages.make
      val wordPropertiesService = WordPropertiesService.make

      Resource.eval(dtoService[F](languages, wordPropertiesService)) >>= { service =>
        import game.wordle.distributed.codecs.circe._

        val routesF: F[HttpRoutes[F]] =
          languages.getSupportedLanguages
            .map(languages => WordleRoutes.make[F](languages, wordPropertiesService))

        Resource.eval(routesF).flatMap(routes => Server.make(uri, service, routes))
      }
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
      import game.wordle.distributed.codecs.circe._

      HttpClient.mkEmberClient(uri).map { client =>
        val serviceDto: Type.Service.Dto[F] =
          HttpClientGameService.make(client)

        Remote.clientApp(
          HttpClientSupportedLanguages.make(client),
          HttpClientWordPropertiesService.make(client),
          serviceDto
        )
      }
    }

    // TODO uri as settings?
    def distributedApp[F[_]: Async: Console: Terminal](uri: Uri): Resource[F, Unit] =
      Remote.distributedApp(uri, clientApp[F])
  }

  object Ws {
    def clientApp[F[_]: Async: Console: Terminal](uri: Uri): Resource[F, Type.RemoteApp[F]] = {
      import game.common.distributed.codecs.circe._
      import game.wordle.distributed.codecs.circe._

      val serviceDtoResource: Resource[F, Type.Service.Dto[F]] =
        WsClientGameService.make(uri.copy(scheme = Some(Uri.Scheme.unsafeFromString("ws"))))

      HttpClient.mkEmberClient(uri).flatMap { httpClient =>
        serviceDtoResource.map { serviceDto =>
          Remote.clientApp(
            HttpClientSupportedLanguages.make(httpClient),
            HttpClientWordPropertiesService.make(httpClient),
            serviceDto
          )
        }
      }
    }

    def distributedApp[F[_]: Async: Console: Terminal](uri: Uri): Resource[F, Unit] =
      Remote.distributedApp(uri, clientApp[F])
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

  def dtoService[F[_]: Async](languages: SupportedLanguages[F], wordPropertiesService: WordPropertiesService[F]): F[Type.Service.Dto[F]] = {
    import game.wordle.distributed.codecs.safeEncoders

    safeEncoders.settingsToDomainEncoder[F](languages).flatMap { implicit settingsEncoder =>
      implicit val guessEncoder = safeEncoders.guessToDomainSafeEncoder(wordPropertiesService)
      import game.wordle.distributed.codecs.unsafeEncoders._
      import game.common.distributed.codecs.ResultEncoders._

      service[F].map { service => service.mapTypes(DtoServerGameService.Codec.make) }
    }
  }
}