package game.common.distributed.server.service

import cats.effect.kernel.Ref
import cats.effect.std.UUIDGen
import cats.effect.{Async, MonadCancelThrow, Resource}
import cats.implicits.{catsSyntaxApplicativeByName, catsSyntaxApplicativeErrorId, catsSyntaxOption, toFlatMapOps, toFunctorOps}
import engine.core.domain.GameStatus
import engine.core.domain.result.GuessResult.GuessResultOps
import game.common.distributed.domain.GameId
import engine.core.services.{GamePlay, GameService}
import game.common.distributed.services.GuessGameApi
import game.common.distributed.utils.{AddResult, Monitor, StoreWithTtl}

import scala.util.control.NoStackTrace

object ServerGuessGameApi {
  //  final class GameRepository[F[_]: Sync, G, R] private(storage: ConcurrentHashMap[GameId, GamePlay[F, G, R]]) {
  //    def find(id: GameId): F[Option[GamePlay[F, G, R]]] =
  //      Sync[F].delay(Option(storage.get(id))) // Option: null -> None conversion
  //
  //    def add(id: GameId, play: GamePlay[F, G, R]): F[Unit] =
  //      Sync[F].delay(storage.put(id, play)).void
  //
  //    def remove(id: GameId): F[Unit] =
  //      Sync[F].delay(storage.remove(id)).void
  //  }
  //
  //  object GameRepository {
  //    def make[F[_]: Sync, G, R]: F[GameRepository[F, G, R]] =
  //      Sync[F].delay(new ConcurrentHashMap[GameId, GamePlay[F, G, R]]())
  //        .map(new GameRepository(_))
  //  }
  //
  //  final case class GameSession[F[_], G, R](
  //    play: GamePlay[F, G, R],
  //    lastAccessedAt: Instant
  //  )

  //  final class GameRepository[F[_]: Sync, G, R] private (
  //    storage: MapRef[F, GameId, Option[GameSession[F, G, R]]]
  //  ) {
  //    def findAndTouch(id: GameId): F[Option[GamePlay[F, G, R]]] =
  //      Clock[F].realTimeInstant.flatMap { now =>
  //        storage(id).modify {
  //          case Some(session) => (Some(session.copy(lastAccessedAt = now)), Some(session.play))
  //          case None => (None, None)
  //        }
  //      }
  //
  //    def add(id: GameId, play: GamePlay[F, G, R]): F[Unit] =
  //      Clock[F].realTimeInstant.flatMap { now =>
  //        storage.setKeyValue(id, GameSession(play, now))
  //      }
  //
  //    def remove(id: GameId): F[Unit] =
  //      storage.unsetKey(id)
  //  }
  sealed trait Error extends NoStackTrace

  object Error {
    case class GameNotFound(gameId: GameId) extends Error
    case object ServerIsFull extends Error
  }

  def make[F[_]: Async, S, G, R: GameStatus](gameService: GameService[F, S, G, R]): Resource[F, GuessGameApi[F, S, G, R]] = {
    StoreWithTtl.make[F, GameId, GamePlay[F, G, R]]().map { gamePlayStore =>
      new GuessGameApi[F, S, G, R] {
        def startGame(settings: S): F[GameId] =
          for {
            gameId <- UUIDGen[F].randomUUID.map(GameId)
            game <- gameService.createGame(settings)
            addResult <- gamePlayStore.add(gameId, game)
            _ <- Error.ServerIsFull.raiseError[F, GameId].whenA(addResult == AddResult.NoCapacity)
          } yield gameId

        def guess(gameId: GameId, guess: G): F[R] =
          for {
            //            gamePlays <- gameSessionState.get
            //            gamePlay <-
            //              Sync[F].delay(gamePlays.getGame(gameId))
            //                .adaptError { case _: NoSuchElementException => GameNotFound(gameId) }

            // game <- gameRepository.find(gameId).orRaise(GameNotFound(gameId))
            // game <- gameRepository.find(gameId).flatMap(_.liftTo[F](GameNotFound(gameId))

            gameOpt <- gamePlayStore.findAndTouch(gameId)
            game <- gameOpt.liftTo[F](Error.GameNotFound(gameId))

            guessResult <- game.makeGuess(guess)
            // guessResult <- Async[F].sleep(5.seconds) >> game.makeGuess(guess)

            // TODO Optional Remove game after 1 hour, if there is no activity
            // В такой ситуации, кстати, это позволяет вообще этот кусок убрать отсюда
            // Это будет отдельный процесс (fiber), который будет чистить кеш. Это позволяет в течение
            // часа получать результат игры. С другой стороны, это позволит делая запрос раз в 1 час, держать
            // игру в памяти. В целом, у меня нет в этом необходимости. Т.к. клиент у меня отображает результат,
            // а потом клиент завершается, и игра уже не нужна.
            _ <- gamePlayStore.remove(gameId).whenA(guessResult.gameIsFinished)
          } yield guessResult
      }
    }
  }
}

object GuardedGuessGameApi {
  object Error {
    case object ConcurrentGuessRequest extends NoStackTrace
  }

  def make[F[_]: MonadCancelThrow: Ref.Make, S, G, R](guessGameApi: GuessGameApi[F, S, G, R]): F[GuessGameApi[F, S, G, R]] =
    Monitor.make[F, GameId].map { monitor =>
      new GuessGameApi[F, S, G, R] {
        def startGame(settings: S): F[GameId] =
          guessGameApi.startGame(settings)

        def guess(gameId: GameId, guess: G): F[R] =
          monitor.tryEnter(gameId).use { acquired =>
            if (acquired) guessGameApi.guess(gameId, guess)
            else Error.ConcurrentGuessRequest.raiseError[F, R]
          }
      }
    }

  implicit class GuessGameApiOps[F[_], S, G, R](private val api: GuessGameApi[F, S, G, R]) extends AnyVal {
    def guarded(implicit F: MonadCancelThrow[F], RM: Ref.Make[F]): F[GuessGameApi[F, S, G, R]] =
      GuardedGuessGameApi.make[F, S, G, R](api)
  }

//  def make2[F[_]: Sync, S, G, R: GameStatus](guessGameApi: GuessGameApi[F, S, G, R]): F[GuessGameApi[F, S, G, R]] = {
//    val TimeOutDurationInSeconds = 5.minutes.toSeconds
//
//    MapRef.ofConcurrentHashMap[F, GameId, Instant]().map { mapRef =>
//      new GuessGameApi[F, S, G, R] {
//        def startGame(settings: S): F[GameId] =
//          for {
//            gameId <- guessGameApi.startGame(settings)
//            now <- Clock[F].realTimeInstant
//            _ <- mapRef.setKeyValue(gameId, now.plusSeconds(TimeOutDurationInSeconds))
//          } yield gameId
//
//        def guess(gameId: GameId, guess: G): F[R] =
//          for {
//            guessResult <- guessGameApi.guess(gameId, guess)
//            _ <- if (guessResult.gameIsFinished)
//
//
//              Sync[F].(guessResult.gameIsFinished)(gameRepository.remove(gameId))
//            // _ <- guessResult.gameIsFinished.whenA(gameRepository.remove(gameId))
//          } yield guessResult
//      }
//    }
//  }
}


//case class ValidationError(message: String) extends NoStackTrace
//
//object ServerGameGuessApiWithValidation {
//  def make[F[_]: Ref.Make: MonadThrow, S, G, R, DS, DG, DR](
//    guessGameApi: GuessGameApi[F, S, G, R]
//  )(implicit
//    sCodec: SettingsCodec[S, DS],
//    gCodec: SettingsCodec[G, DG],
//    rCodec: SettingsCodec[R, DR]
//  ): F[GuessGameApi[F, DS, DG, DR]] =
//    Ref.of[F, Map[GameId, S]](Map.empty).map { settingsProvider =>
//      new GuessGameApi[F, DS, DG, DR] {
//        def startGame(settingsDto: DS): F[GameId] =
//          sCodec.toDomain(settingsDto) match {
//            case Left(err) => MonadThrow[F].pure(ValidationError(err))
//            case Right(settings) =>
//              guessGameApi.startGame(settings)
//                .flatTap{ gameId =>
//                  settingsProvider.update(_.updated(gameId, settings))
//                }
//          }
//
//        def guess(gameId: GameId, guessDto: DG): F[DR] = {
//          settingsProvider.
//
//
//      }
//    }
// }