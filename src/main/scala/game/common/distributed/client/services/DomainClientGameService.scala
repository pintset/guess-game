package game.common.distributed.client.services

import cats.MonadThrow
import cats.implicits.catsSyntaxApplicativeId
import cats.syntax.either._
import game.common.distributed.codecs.{GuessCodec, ResultCodec, SettingsCodec}
import game.common.distributed.services.{GameServiceCodec, GamePlayCodec}

import scala.util.control.NoStackTrace

object DomainClientGameService {
  object Error {
    case class ValidationFailure(message: String) extends NoStackTrace
  }

  object Codec {
    def make[F[_]: MonadThrow, S, G, R, TS, TG, TR](implicit
      sCodec: SettingsCodec[S, TS],
      gCodec: GuessCodec[S, G, TG],
      rCodec: ResultCodec[R, TR]
    ): GameServiceCodec[F, TS, TG, TR, S, G, R] =
      new GameServiceCodec[F, TS, TG, TR, S, G, R] {
        def encodeSettings(settings: S): F[TS] =
          sCodec.toDto(settings).pure[F]

        def makeGamePlayCodec(dtoSettings: TS, settings: S): F[GamePlayCodec[F, TG, TR, G, R]] =
          new GamePlayCodec[F, TG, TR, G, R] {
            def encodeGuess(guess: G): F[TG] =
              gCodec.toDto(guess).pure[F]

            // TODO No need for validation here. It's a server response. It cannot be wrong
            // TODO Но ты не можешь тут просто убрать валидацию. Тебе её нужно убрать на уровне Result
            // TODO Скорее всего на уровне Result она тебе никогда нужна.
            // TODO Но тебе тогда нужен gCodec, который умеет конвертировать в режиме unsafe. А это нужно передавать
            // TODO Какой-то маппер всё равно.
            def decodeResult(result: TR): F[R] =
              rCodec.toDomainUnsafe(result).pure[F]
//                .leftMap(Error.ValidationFailure)
//                .liftTo[F]
          }
            .pure[F]
      }
  }
}