package game.number.distributed.server.service

import cats.effect.implicits.genSpawnOps
import cats.{Functor, Monad, MonadThrow}
import cats.effect.{Async, Clock, Ref, Temporal}
import cats.effect.kernel.{GenConcurrent, Sync}
import cats.effect.std.{MapRef, UUIDGen}
import cats.implicits.{catsSyntaxFlatMapOps, catsSyntaxMonadError, toFlatMapOps, toFunctorOps, toTraverseOps}
import engine.core.domain.GameId
import engine.core.syntax.GuessResultOps
import engine.service.core.{GamePlay, GameService, GameStatus}
import engine.service.core.GameSession.GameSessionState
import game.number.distributed.SettingsCodec
import game.number.distributed.client.GuessGameApi
import game.number.distributed.server.service.BusinessError.GameNotFound

import java.time.Instant
import scala.util.control.NoStackTrace
import java.util.concurrent.ConcurrentHashMap
import scala.collection.JavaConverters.{collectionAsScalaIterableConverter, enumerationAsScalaIteratorConverter}
import scala.concurrent.duration.DurationInt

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

  final class GameRepository[F[_]: Sync, G, R] private (
    storage: MapRef[F, GameId, Option[GameSession[F, G, R]]]
  ) {
    def findAndTouch(id: GameId): F[Option[GamePlay[F, G, R]]] =
      Clock[F].realTimeInstant.flatMap { now =>
        storage(id).modify {
          case Some(session) => (Some(session.copy(lastAccessedAt = now)), Some(session.play))
          case None => (None, None)
        }
      }

    def add(id: GameId, play: GamePlay[F, G, R]): F[Unit] =
      Clock[F].realTimeInstant.flatMap { now =>
        storage.setKeyValue(id, GameSession(play, now))
      }

    def remove(id: GameId): F[Unit] =
      storage.unsetKey(id)
  }

  object GameRepository {
    def make[F[_]: Async, G, R]: F[GameRepository[F, G, R]] = {
      def removeExpiredGames(chm: ConcurrentHashMap[GameId, GameSession[F, G, R]], gameRepository: GameRepository[F, G, R]): F[Unit] =
        Clock[F].realTimeInstant.flatMap { now =>
          Sync[F].delay {
            val threshold = now.minusSeconds(5.minutes.toSeconds)

            chm.entrySet().asScala.iterator
              .collect { case entry if entry.getValue.lastAccessedAt.isBefore(threshold) => entry.getKey }
              .toList
          }
        }.flatMap { expiredIds =>
          expiredIds.traverse(gameRepository.remove).void
        }

      for {
        chm <- Sync[F].delay(new ConcurrentHashMap[GameId, GameSession[F, G, R]])
        repo = new GameRepository(MapRef.fromConcurrentHashMap(chm))
        remover = removeExpiredGames(chm, repo)
        _ <-
          Temporal[F].sleep(1.minute)
            .flatMap(_ => remover)
            .foreverM[Unit]
            .start

      } yield repo
    }
  }

  def make[F[_]: Async, S, G, R: GameStatus](gameService: GameService[F, S, G, R]): F[GuessGameApi[F, S, G, R]] = {
    GameRepository.make[F, G, R].map { gameRepository =>
      new GuessGameApi[F, S, G, R] {
        def startGame(settings: S): F[GameId] =
          for {
            gameId <- UUIDGen[F].randomUUID.map(GameId)
            game <- gameService.createGame(settings)
            _ <- gameRepository.add(gameId, game)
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