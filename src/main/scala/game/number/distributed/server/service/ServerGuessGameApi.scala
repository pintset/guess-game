package game.number.distributed.server.service

import cats.effect.implicits.genSpawnOps
import cats.{Functor, Monad, MonadThrow}
import cats.effect.{Async, Clock, Ref, Resource, Temporal}
import cats.effect.kernel.{GenConcurrent, Sync}
import cats.effect.std.{MapRef, Semaphore, UUIDGen}
import cats.implicits.{catsSyntaxApplicativeErrorId, catsSyntaxApplicativeId, catsSyntaxApplyOps, catsSyntaxFlatMapOps, catsSyntaxMonadError, toFlatMapOps, toFunctorOps, toTraverseOps}
import engine.core.domain.GameId
import engine.core.syntax.GuessResultOps
import engine.service.core.{GamePlay, GameService, GameStatus}
import engine.service.core.GameSession.GameSessionState
import game.number.distributed.{Monitor, SettingsCodec}
import game.number.distributed.client.GuessGameApi
import game.number.distributed.server.service.BusinessError.GameNotFound

import java.time.Instant
import scala.util.control.NoStackTrace
import java.util.concurrent.ConcurrentHashMap
import scala.concurrent.duration.{DurationInt, FiniteDuration}

sealed trait BusinessError extends NoStackTrace
object BusinessError {
  case class GameNotFound(gameId: GameId) extends BusinessError
}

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

  final case class GameSession[F[_], G, R](
    play: GamePlay[F, G, R],
    lastAccessedAt: Instant
  )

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

  sealed trait AddResult
  object AddResult {
    case object Added extends AddResult
    case object DuplicateId extends AddResult
    case object NoCapacity extends AddResult
  }

  final class GameRepository[F[_]: Sync, G, R] private (
    chm: ConcurrentHashMap[GameId, GameSession[F, G, R]],
    maxSoftCapacity: Int
  ) {
    def findAndTouch(id: GameId): F[Option[GamePlay[F, G, R]]] =
      Clock[F].realTimeInstant.map { now =>
        Option(chm.computeIfPresent(id, (_, session) => session.copy(lastAccessedAt = now))).map(_.play)
      }

    def add(id: GameId, play: GamePlay[F, G, R]): F[AddResult] =
      Sync[F].delay(chm.size()).flatMap { size =>
        if (size >= maxSoftCapacity) AddResult.NoCapacity.pure[F].widen
        else
          Clock[F].realTimeInstant.flatMap { now =>
            Sync[F].delay {
              val existing = chm.putIfAbsent(id, GameSession(play, now))
              if (existing == null) AddResult.Added
              else AddResult.DuplicateId
            }
          }
      }

    def remove(id: GameId): F[Unit] =
      Sync[F].delay(chm.remove(id)).void
  }

  object GameRepository {
    def make[F[_]: Async, G, R](maxSoftCapacity: Int = 1_000_000): Resource[F, GameRepository[F, G, R]] = {
      val CleanupInterval = 1.minute
      val GameTtl = 5.minutes

//      val CleanupInterval = 30.seconds
//      val GameTtl = 1.minute

      def removeExpired(chm: ConcurrentHashMap[GameId, GameSession[F, G, R]], ttl: FiniteDuration): F[Unit] =
        Clock[F].realTimeInstant.flatMap { now =>
          Sync[F].delay {
            val threshold = now.minusMillis(ttl.toMillis)
            chm.entrySet().removeIf(entry => entry.getValue.lastAccessedAt.isBefore(threshold))
          }.void
        }

      def cleanupLoop(chm: ConcurrentHashMap[GameId, GameSession[F, G, R]]): F[Unit] =
        (Temporal[F].sleep(CleanupInterval) *> removeExpired(chm, GameTtl)).foreverM

      Resource.eval(Sync[F].delay(new ConcurrentHashMap[GameId, GameSession[F, G, R]]((maxSoftCapacity * 1.35).toInt)))
        .flatTap(chm => cleanupLoop(chm).background)
        .map(chm => new GameRepository(chm, maxSoftCapacity))
    }
  }

  def make[F[_]: Async, S, G, R: GameStatus](gameService: GameService[F, S, G, R]): Resource[F, GuessGameApi[F, S, G, R]] = {
    GameRepository.make[F, G, R]().map { gameRepository =>
      new GuessGameApi[F, S, G, R] {
        def startGame(settings: S): F[GameId] =
          for {
            gameId <- UUIDGen[F].randomUUID.map(GameId)
            game <- gameService.createGame(settings)
            addResult <- gameRepository.add(gameId, game)
            _ <- Sync[F].whenA(addResult == AddResult.NoCapacity)(ServerIsFullError.raiseError[F, GameId])
          } yield gameId

        def guess(gameId: GameId, guess: G): F[R] =
          for {
            //            gamePlays <- gameSessionState.get
            //            gamePlay <-
            //              Sync[F].delay(gamePlays.getGame(gameId))
            //                .adaptError { case _: NoSuchElementException => GameNotFound(gameId) }

            // game <- gameRepository.find(gameId).orRaise(GameNotFound(gameId))
            // game <- gameRepository.find(gameId).flatMap(_.liftTo[F](GameNotFound(gameId))

            gameOpt <- gameRepository.findAndTouch(gameId)
            game <- MonadThrow[F].fromOption(gameOpt, GameNotFound(gameId))

            guessResult <- game.makeGuess(guess)

            // TODO Optional Remove game after 1 hour, if there is no activity
            // В такой ситуации, кстати, это позволяет вообще этот кусок убрать отсюда
            // Это будет отдельный процесс (fiber), который будет чистить кеш. Это позволяет в течение
            // часа получать результат игры. С другой стороны, это позволит делая запрос раз в 1 час, держать
            // игру в памяти. В целом, у меня нет в этом необходимости. Т.к. клиент у меня отображает результат,
            // а потом клиент завершается, и игра уже не нужна.
            _ <- Sync[F].whenA(guessResult.gameIsFinished)(gameRepository.remove(gameId))
            // _ <- guessResult.gameIsFinished.whenA(gameRepository.remove(gameId))
          } yield guessResult
      }
    }
  }

  case object ConcurrentRequestError extends NoStackTrace
  case object ServerIsFullError extends NoStackTrace

  // TODO OPS (throttled)
  def makeMonitored[F[_]: Async, S, G, R](guessGameApi: GuessGameApi[F, S, G, R]): F[GuessGameApi[F, S, G, R]] =
    Monitor.make[F, GameId].map { monitor =>
      new GuessGameApi[F, S, G, R] {
        def startGame(settings: S): F[GameId] =
          guessGameApi.startGame(settings)

        def guess(gameId: GameId, guess: G): F[R] =
          monitor.tryEnter(gameId).use { acquired =>
            if (acquired) guessGameApi.guess(gameId, guess)
            else ConcurrentRequestError.raiseError[F, R]
          }
      }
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