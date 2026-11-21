package game.common.distributed.client.common.services

import cats.MonadThrow
import cats.implicits.catsSyntaxApplicativeId
import game.common.distributed.codecs.UnsafeEncoder
import game.common.distributed.services.{GamePlayCodec, GameServiceCodec}

// TODO Rename/Refactor
object DomainClientGameService {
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

            def decodeResult(result: TR): R =
              rCodec.encode(result)
          }
            .pure[F]
      }
  }
}