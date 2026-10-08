package game.common.distributed.client.services

import cats.MonadThrow
import cats.implicits.catsSyntaxApplicativeId
import cats.syntax.either._
import engine.core.services.GameService
import game.common.distributed.codecs.{GuessCodec, ResultCodec, SettingsCodec}
import game.common.distributed.services.{GameCodec, GamePlayCodec, TypeConversionGameServiceDecorator}

import scala.util.control.NoStackTrace

object DomainClientGameService {
  object Error {
    case class ValidationFailure(message: String) extends NoStackTrace
  }

  object GameCodec {
    def make[F[_]: MonadThrow, S, G, R, TS, TG, TR](implicit
      sCodec: SettingsCodec[S, TS],
      gCodec: GuessCodec[S, G, TG],
      rCodec: ResultCodec[S, R, TR]
    ): GameCodec[F, TS, TG, TR, S, G, R] =
      new GameCodec[F, TS, TG, TR, S, G, R] {
        def encodeSettings(settings: S): F[TS] =
          sCodec.toDto(settings).pure[F]

        def makeGamePlayCodec(dtoSettings: TS, settings: S): F[GamePlayCodec[F, TG, TR, G, R]] =
          new GamePlayCodec[F, TG, TR, G, R] {
            def encodeGuess(guess: G): F[TG] =
              gCodec.toDto(guess).pure[F]

            // TODO No need for validation here. It's a server response. It cannot be wrong
            def decodeResult(result: TR): F[R] =
              rCodec.toDomain(settings, result)
                .leftMap(Error.ValidationFailure)
                .liftTo[F]
          }
            .pure[F]
      }
  }

  def make[F[_]: MonadThrow, S, G, R, TS, TG, TR](dtoService: GameService[F, TS, TG, TR])(implicit
    sCodec: SettingsCodec[S, TS],
    gCodec: GuessCodec[S, G, TG],
    rCodec: ResultCodec[S, R, TR]
  ): GameService[F, S, G, R] =
    TypeConversionGameServiceDecorator.make(dtoService, GameCodec.make)
}