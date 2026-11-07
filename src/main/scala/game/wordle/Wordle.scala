package game.wordle

import cats.ApplicativeThrow
import cats.effect.{Async, Resource, Sync}
import cats.effect.std.Random
import cats.implicits.{catsSyntaxApplicativeId, catsSyntaxFlatMapOps, toFunctorOps}
import engine.core.services
import engine.core.domain.GameConfig
import engine.core.effects.Terminal
import engine.core.programs.GuessGame
import engine.core.services.GameSettings
import engine.feedback.services.FeedbackGameService
import fs2.io.file.Files
import game.common.GameType
import game.common.distributed.client.HttpGuessGameApp.HttpGuessGameAppOps
import game.common.distributed.client.services.{DomainClientGameService, HttpClient, HttpClientGameService, WsClient, WsClientGameService}
import game.common.distributed.server.Server
import game.wordle.Type.HttpApp
import game.wordle.distributed.dto.WordleSettingsDto
import game.wordle.domain.{Guess, WordleSettings}
import game.wordle.services.{SupportedLanguages, WordPropertiesService, WordleGuessAnalyzer, WordleGuessParser, WordleSecretGenerator}
import org.http4s.{HttpRoutes, Uri}
import org.http4s.server.Server
import cats.implicits._
import game.common.distributed.server.services.DtoServerGameService
import game.common.distributed.services.TypeConversionGameServiceDecorator.GameServiceOps
import game.wordle.distributed.client.services.{HttpClientSupportedLanguages, HttpClientWordPropertiesService}
import game.wordle.distributed.server.WordleRoutes

import scala.util.control.NoStackTrace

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
  type HttpApp[F[_]] = Common.Domain[GameType.HttpGuessGame, F]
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

    // WordleGuessParser
    def app[F[_]: Async: Terminal]: F[Type.App[F]] = {
      import game.wordle.common.GuessResultShowInstances._

      val supportedLanguages = SupportedLanguages.make[F]
      val wordProperties = WordPropertiesService.make[F]

      Wordle.service.map { service =>
        GuessGame.mkConsoleGame[F](
          service,
          settings(supportedLanguages),
          WordleGuessParser.make[F](wordProperties)
        )
      }
    }
  }

  object Http {
    def clientApp[F[_]: Async: Terminal](uri: Uri): Resource[F, Type.HttpApp[F]] = {
      import game.wordle.common.GuessResultShowInstances._
      import game.common.distributed.codecs.circe._
      import game.wordle.distributed.codecs.circe._
      import game.wordle.distributed.codecs.unsafeEncoders._
      import game.common.distributed.codecs.ResultEncoders._

      HttpClient.mkEmberClient(uri).map { client =>
        val languages = HttpClientSupportedLanguages.make(client)
        val wordProperties = HttpClientWordPropertiesService.make(client)

        val serviceDto: Type.Service.Dto[F] =
          HttpClientGameService.make(client)
        val service: Type.Service.Domain[F] =
          serviceDto.mapTypes(DomainClientGameService.Codec.make)

        GuessGame.mkConsoleGame[F](
          service,
          Console.settings(languages),
          WordleGuessParser.make[F](wordProperties)
        ).asInstanceOf[Type.HttpApp[F]]
      }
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
    def distributedApp[F[_]: Async: Terminal](uri: Uri): Resource[F, Unit] =
      serverApp[F](uri).flatMap { _ =>
        clientApp[F](uri).evalMap { client: HttpApp[F] => client.runWithRecovery }
      }
  }

  object Ws {
    def clientApp[F[_]: Async: Terminal](uri: Uri): Resource[F, Type.HttpApp[F]] = {
      import game.wordle.common.GuessResultShowInstances._
      import game.common.distributed.codecs.circe._
      import game.wordle.distributed.codecs.circe._
      import game.wordle.distributed.codecs.unsafeEncoders._
      import game.common.distributed.codecs.ResultEncoders._

      (HttpClient.mkEmberClient(uri), WsClient.make(uri)).mapN { (httpClient, wsClient) =>
        val languages = HttpClientSupportedLanguages.make(httpClient)
        val wordProperties = HttpClientWordPropertiesService.make(httpClient)

        val serviceDto: Type.Service.Dto[F] =
          WsClientGameService.make(wsClient.pure[F])
        val service: Type.Service.Domain[F] =
          serviceDto.mapTypes(DomainClientGameService.Codec.make)

        GuessGame.mkConsoleGame[F](
          service,
          Console.settings(languages),
          WordleGuessParser.make[F](wordProperties)
        ).asInstanceOf[Type.HttpApp[F]]
      }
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
    def distributedApp[F[_]: Async: Terminal](uri: Uri): Resource[F, Unit] =
      serverApp[F](uri).flatMap { _ =>
        clientApp[F](uri.copy(scheme = Some(Uri.Scheme.unsafeFromString("ws"))))
          .evalMap { client: HttpApp[F] => client.runWithRecovery }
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