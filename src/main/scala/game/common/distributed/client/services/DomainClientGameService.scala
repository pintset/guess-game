package game.common.distributed.client.services

import cats.MonadThrow
import cats.implicits.{toFlatMapOps, toFunctorOps}
import cats.syntax.either._
import engine.core.services.{GamePlay, GameService}
import game.common.distributed.codecs.{GuessCodec, ResultCodec, SettingsCodec}
import game.common.distributed.server.services.DtoServerGameService

object DomainClientGameService {
  def make[F[_]: MonadThrow, S, G, R, TS, TG, TR](dtoService: GameService[F, TS, TG, TR])(implicit
    sCodec: SettingsCodec[S, TS],
    gCodec: GuessCodec[S, G, TG],
    rCodec: ResultCodec[S, R, TR]
  ): GameService[F, S, G, R] =
    new GameService[F, S, G, R] {
      def createGame(settings: S): F[GamePlay[F, G, R]] =
        dtoService.createGame(sCodec.toDto(settings)).map { gamePlay =>
          new GamePlay[F, G, R] {
            def makeGuess(guess: G): F[R] =
              gamePlay.makeGuess(gCodec.toDto(guess)).flatMap { r =>
                rCodec.toDomain(settings, r)
                  .leftMap(DtoServerGameService.Error.ValidationFailure)
                  .liftTo[F]
              }
          }
        }
    }
}