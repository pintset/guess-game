package game.number.distributed.client

import cats.effect.implicits.genConcurrentOps_
import cats.implicits._
import cats.effect.Concurrent
import engine.service.core.{GamePlay, GameService}
import game.number.distributed.server.service.GameServiceWithValidation.ValidationError
import game.number.distributed.{GuessCodec, ResultCodec, SettingsCodec}

object RemoteGameService {
  def make[F[_]: Concurrent, S, G, R](client: GuessGameApi[F, S, G, R]): GameService[F, S, G, R] = settings =>
    client
      .startGame(settings)
      .memoize
      .map { gameIdF =>
        guess => gameIdF >>= { gameId => client.guess(gameId, guess) }
      }
}

// TODO По идее, подав другие (обратные функции) я должен получить фактически одинаковые реализации
object RemoteGameServiceDto {
  def make[F[_]: Concurrent, S, G, R, DS, DG, DR](service: GameService[F, DS, DG, DR])(implicit
    sCodec: SettingsCodec[S, DS],
    gCodec: GuessCodec[S, G, DG],
    rCodec: ResultCodec[S, R, DR]
  ): GameService[F, S, G, R] = new GameService[F, S, G, R] {
    def createGame(settings: S): F[GamePlay[F, G, R]] =
      service.createGame(sCodec.toDto(settings)).map { gamePlay =>
        new GamePlay[F, G, R] {
          def makeGuess(guess: G): F[R] =
            gamePlay.makeGuess(gCodec.toDto(guess)).flatMap(r => rCodec.toDomain(settings, r) match {
              case Left(err) => Concurrent[F].raiseError(ValidationError(err))
              case Right(result) => Concurrent[F].pure(result)
            })
        }
      }
    }
}