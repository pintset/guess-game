package game.common.distributed.client.services

import cats.MonadThrow
import cats.implicits.catsSyntaxApplicativeId
import cats.syntax.either._
import game.common.distributed.codecs.UnsafeEncoder
import game.common.distributed.services.{GamePlayCodec, GameServiceCodec}

import scala.util.control.NoStackTrace

object DomainClientGameService {
  object Error {
    case class ValidationFailure(message: String) extends NoStackTrace
  }

  object Codec {
    def make[F[_]: MonadThrow, S, G, R, TS, TG, TR](implicit
      sCodec: UnsafeEncoder[S, TS],
      gCodec: UnsafeEncoder[G, TG],
      rCodec: UnsafeEncoder[TR, R]
    ): GameServiceCodec[F, TS, TG, TR, S, G, R] =
      new GameServiceCodec[F, TS, TG, TR, S, G, R] {
        def encodeSettings(settings: S): F[TS] =
          sCodec.encode(settings).pure[F]

        def makeGamePlayCodec(dtoSettings: TS, settings: S): F[GamePlayCodec[F, TG, TR, G, R]] =
          new GamePlayCodec[F, TG, TR, G, R] {
            def encodeGuess(guess: G): F[TG] =
              gCodec.encode(guess).pure[F]

            // TODO No need for validation here. It's a server response. It cannot be wrong
            // TODO Но ты не можешь тут просто убрать валидацию. Тебе её нужно убрать на уровне Result
            // TODO Скорее всего на уровне Result она тебе никогда нужна.
            // TODO Но тебе тогда нужен gCodec, который умеет конвертировать в режиме unsafe. А это нужно передавать
            // TODO Какой-то маппер всё равно.
            def decodeResult(result: TR): R =
              rCodec.encode(result)
              //rCodec.encode(result).pure[F]
//                .leftMap(Error.ValidationFailure)
//                .liftTo[F]
          }
            .pure[F]
      }
  }
}