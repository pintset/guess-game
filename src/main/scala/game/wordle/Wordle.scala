package game.wordle

import cats.Applicative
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
import game.wordle.domain.WordleSettings
import game.wordle.standalone.services.{WordleGuessAnalyzer, WordleGuessParser, WordleSecretGenerator}
import org.http4s.Uri
import org.http4s.server.Server

object Type {
  object Common {
    // type Domain[C[_[_], _, _, _], F[_]] = GameType.Domain[C, F, WordleSettings, Guess, List[String]]
    type Domain[C[_[_], _, _, _], F[_]] = GameType.Domain[C, F, WordleSettings, String, List[String]]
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
    def settings[F[_]: Applicative]: GameSettings[F, WordleSettings] =
      new GameSettings[F, WordleSettings] {
        def getSettings: F[WordleSettings] =
          WordleSettings(
            Path("guess_words.txt"),
            Path("valid_words.txt"),
            5
          ).pure[F]
      }

    // WordleGuessParser
    def app[F[_]: Async: Terminal]: F[Type.App[F]] = {
      import game.wordle.common.GuessResultShowInstances._

      Wordle.service.map { service =>
        GuessGame.mkConsoleGame[F](
          service,
          settings,
          WordleGuessParser.make[F]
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

      serviceResource.map { service =>
        import game.wordle.distributed.codecs.dto._
        import game.common.distributed.codecs.ResultCodecs._

        GuessGame.mkConsoleGame[F](
          DomainClientGameService.make(service),
          Console.settings,
          WordleGuessParser.make[F]
        ).asInstanceOf[Type.HttpApp[F]]
      }
    }

    def serverApp[F[_]: Async](uri: Uri): Resource[F, Server] =
      Resource.eval(dtoService[F]) >>= { service =>
        import game.wordle.distributed.codecs.circe._

        Server.make(uri, service)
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

  def dtoService[F[_]: Async]: F[Type.Service.Dto[F]] =
    service[F].map { service =>
      import game.wordle.distributed.codecs.dto._
      import game.common.distributed.codecs.ResultCodecs._

      DtoServerGameService.make(service)
    }
}
