package game.common.distributed.server.services

import cats.MonadThrow
import cats.implicits.catsSyntaxApplicativeId
import cats.syntax.either._
import engine.core.services.{GamePlay, GameService}
import game.common.distributed.codecs.{GuessCodec, ResultCodec, SettingsCodec}
import game.common.distributed.services.{GameCodec, GamePlayCodec, TypeConversionGameServiceDecorator}

import scala.util.control.NoStackTrace

object DtoServerGameService {
  object Error {
    case class ValidationFailure(message: String) extends NoStackTrace
  }

  // TODO Server Side codec. Requires validation because can be accessed directly
  object GameCodec {
    def make[F[_]: MonadThrow, S, G, R, TS, TG, TR](implicit
      sCodec: SettingsCodec[S, TS],
      gCodec: GuessCodec[S, G, TG],
      rCodec: ResultCodec[S, R, TR]
    ): GameCodec[F, S, G, R, TS, TG, TR] =
      new GameCodec[F, S, G, R, TS, TG, TR] {
        def encodeSettings(settingsDto: TS): F[S] =
          sCodec.toDomain(settingsDto).leftMap(Error.ValidationFailure).liftTo[F]

        def makeGamePlayCodec(settings: S, dtoSettings: TS): F[GamePlayCodec[F, G, R, TG, TR]] =
          new GamePlayCodec[F, G, R, TG, TR] {
            def encodeGuess(guessDto: TG): F[G] =
              gCodec.toDomain(settings, guessDto).leftMap(Error.ValidationFailure).liftTo[F]

            def decodeResult(result: R): F[TR] =
              rCodec.toDto(result).pure[F]
          }
            .pure[F]
      }
  }

  def make[F[_]: MonadThrow, S, G, R, TS, TG, TR](gameService: GameService[F, S, G, R])(implicit
    sCodec: SettingsCodec[S, TS],
    gCodec: GuessCodec[S, G, TG],
    rCodec: ResultCodec[S, R, TR]
  ): GameService[F, TS, TG, TR] =
    TypeConversionGameServiceDecorator.make(gameService, GameCodec.make)
}