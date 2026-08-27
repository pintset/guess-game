package game.number.distributed

import cats.Monad
import cats.implicits.{toFlatMapOps, toFunctorOps}
import engine.service.core.{GamePlay, GameService}

// T – Transfer Object
// D – Domain Object
trait SettingsCodec[D, T] {
  def toDomain(dto: T): Either[String, D]
  def toDto(domain: D): T
}

trait GuessCodec[S, D, T] {
  def toDomain(settings: S, dto: T): Either[String, D]
  def toDto(domain: D): T
}

trait ResultCodec[S, D, T] {
  def toDomain(settings: S, dto: T): Either[String, D]
  def toDto(domain: D): T
}

object GameService {
  implicit class GameServiceOps[F[_]: Monad, S, G, R](gameService: GameService[F, S, G, R]) {
    def mapService[DS, DG, DR](
      mapSettings: DS => F[S],
      mapGuess: (S, DG) => F[G],
      mapResult: (S, R) => F[DR]
    ): GameService[F, DS, DG, DR] = new GameService[F, DS, DG, DR] {
      def createGame(settings: DS): F[GamePlay[F, DG, DR]] =
        mapSettings(settings).flatMap { settings =>
          gameService.createGame(settings)
            .map { gamePlay =>
              new GamePlay[F, DG, DR] {
                def makeGuess(guess: DG): F[DR] =
                  mapGuess(settings, guess)
                    .flatMap(gamePlay.makeGuess)
                    .flatMap(mapResult(settings, _))
              }
            }
        }
    }
  }
}