package game.common.distributed.server.services

import cats.MonadThrow
import cats.implicits.catsSyntaxApplicativeId
import cats.syntax.either._
import game.common.distributed.codecs.{UnsafeEncoder, ValidatedEncoder}
import game.common.distributed.services.{GamePlayCodec, GameServiceCodec}

import scala.util.control.NoStackTrace

object DtoServerGameService {
  object Error {
    case class ValidationFailure(message: String) extends NoStackTrace
  }

  // TODO Server Side codec. Requires validation because can be accessed directly
  object Codec {
    def make[F[_]: MonadThrow, S, G, R, TS, TG, TR](implicit
      sCodec: ValidatedEncoder[Any, TS, S],
      gCodec: ValidatedEncoder[S, TG, G],
      rCodec: UnsafeEncoder[R, TR]
    ): GameServiceCodec[F, S, G, R, TS, TG, TR] =
      new GameServiceCodec[F, S, G, R, TS, TG, TR] {
        def encodeSettings(settingsDto: TS): F[S] =
          sCodec.encode((), settingsDto).leftMap(Error.ValidationFailure).liftTo[F]

        def makeGamePlayCodec(settings: S, dtoSettings: TS): F[GamePlayCodec[F, G, R, TG, TR]] =
          new GamePlayCodec[F, G, R, TG, TR] {
            def encodeGuess(guessDto: TG): F[G] =
              gCodec.encode(settings, guessDto).leftMap(Error.ValidationFailure).liftTo[F]

            def decodeResult(result: R): F[TR] =
              rCodec.encode(result).pure[F]
          }
            .pure[F]
      }
  }
}