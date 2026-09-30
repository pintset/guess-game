package game.common.distributed.server.services

import cats.MonadThrow
import cats.implicits.{toFlatMapOps, toFunctorOps}
import cats.syntax.either._
import engine.core.services.{GamePlay, GameService}
import game.common.distributed.codecs.{GuessCodec, ResultCodec, SettingsCodec}

import scala.util.control.NoStackTrace

object DtoServerGameService {
  object Error {
    case class ValidationFailure(message: String) extends NoStackTrace
  }

  def make[F[_]: MonadThrow, S, G, R, TS, TG, TR](gameService: GameService[F, S, G, R])(implicit
    sCodec: SettingsCodec[S, TS],
    gCodec: GuessCodec[S, G, TG],
    rCodec: ResultCodec[S, R, TR]
  ): GameService[F, TS, TG, TR] = new GameService[F, TS, TG, TR] {
    def createGame(settingsDto: TS): F[GamePlay[F, TG, TR]] =
      sCodec.toDomain(settingsDto).leftMap(Error.ValidationFailure).liftTo[F]
        .flatMap { settings =>
          gameService.createGame(settings)
            .map { gamePlay =>
              new GamePlay[F, TG, TR] {
                def makeGuess(guessDto: TG): F[TR] =
                  gCodec.toDomain(settings, guessDto).leftMap(Error.ValidationFailure).liftTo[F]
                    .flatMap(guess => gamePlay.makeGuess(guess).map(rCodec.toDto))
              }
            }
        }
  }
}