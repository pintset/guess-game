package game.number.distributed.server.service

import cats.{Functor, Monad, MonadThrow}
import cats.effect.Ref
import cats.effect.kernel.Sync
import cats.effect.std.UUIDGen
import cats.implicits.{catsSyntaxMonadError, toFlatMapOps, toFunctorOps}
import engine.core.domain.GameId
import engine.core.syntax.GuessResultOps
import engine.service.core.{GamePlay, GameService, GameStatus}
import engine.service.core.GameSession.GameSessionState
import game.number.distributed.SettingsCodec
import game.number.distributed.client.GuessGameApi
import game.number.distributed.server.service.BusinessError.GameNotFound

import scala.util.control.NoStackTrace

sealed trait BusinessError extends NoStackTrace
object BusinessError {
  case class GameNotFound(gameId: GameId) extends BusinessError
}

object ServerGuessGameApi {
  def make[F[_]: Sync: Ref.Make, S, G, R: GameStatus](gameService: GameService[F, S, G, R]): F[GuessGameApi[F, S, G, R]] =
    Ref.of[F, GameSessionState[GamePlay[F, G, R]]](GameSessionState.empty).map { gameSessionState =>
      new GuessGameApi[F, S, G, R] {
        def startGame(settings: S): F[GameId] =
          for {
            gameId <- UUIDGen[F].randomUUID.map(GameId)
            gamePlay <- gameService.createGame(settings)

            _ <- gameSessionState.update(games =>
              games.updateGame(gameId, gamePlay)
            )
          } yield gameId

        def guess(gameId: GameId, guess: G): F[R] =
          for {
            gamePlays <- gameSessionState.get
            gamePlay <-
              Sync[F].delay(gamePlays.getGame(gameId))
                .adaptError { case _: NoSuchElementException => GameNotFound(gameId) }

            guessResult <- gamePlay.makeGuess(guess)

            // TODO Optional Remove game after 1 hour, if there is no activity
            // В такой ситуации, кстати, это позволяет вообще этот кусок убрать отсюда
            // Это будет отдельный процесс (fiber), который будет чистить кеш. Это позволяет в течение
            // часа получать результат игры. С другой стороны, это позволит делая запрос раз в 1 час, держать
            // игру в памяти. В целом, у меня нет в этом необходимости. Т.к. клиент у меня отображает результат,
            // а потом клиент завершается, и игра уже не нужна.
            _ <-
              if (guessResult.gameIsFinished)
                gameSessionState.update { games => games.removeGame(gameId) }
              else
                Sync[F].unit

          } yield guessResult
      }
  }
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