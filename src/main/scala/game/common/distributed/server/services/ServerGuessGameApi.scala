package game.common.distributed.server.services

import cats.Functor
import cats.effect.kernel.Sync
import cats.effect.std.{SecureRandom, UUIDGen}
import cats.effect.{Async, Resource}
import cats.implicits.{catsSyntaxApplicativeByName, catsSyntaxApplicativeErrorId, catsSyntaxOption, toFlatMapOps, toFunctorOps}
import engine.core.domain.GameStatus
import engine.core.domain.result.GuessResult.GuessResultOps
import game.common.distributed.dto.GameId
import engine.core.services.{GamePlay, GameService}
import game.common.distributed.services.GuessGameApi
import game.common.distributed.utils.{AddResult, StoreWithTtl}

import scala.util.control.NoStackTrace

object ServerGuessGameApi {
  sealed trait Error extends NoStackTrace
  object Error {
    case class  GameNotFound(gameId: GameId) extends Error
    case object ServerIsFull                 extends Error
  }

  def make[F[_]: Async, S, G, R: GameStatus](
    gameService: GameService[F, S, G, R]
  ): Resource[F, GuessGameApi[F, S, G, R]] =
    StoreWithTtl.make[F, GameId, GamePlay[F, G, R]]().map { gamePlayStore =>
      new GuessGameApi[F, S, G, R] {
        def startGame(settings: S): F[GameId] =
          for {
            uuidGen   <- SecureRandom.javaSecuritySecureRandom[F].map { implicit random => UUIDGen.fromSecureRandom[F] }
            gameId    <- uuidGen.randomUUID.map(GameId)
            game      <- gameService.createGame(settings)
            addResult <- gamePlayStore.add(gameId, game)
            _         <- Error.ServerIsFull.raiseError[F, GameId].whenA(addResult == AddResult.NoCapacity)
          } yield gameId

        def guess(gameId: GameId, guess: G): F[R] =
          for {
            gameOpt     <- gamePlayStore.findAndTouch(gameId)
            game        <- gameOpt.liftTo[F](Error.GameNotFound(gameId))

            guessResult <- game.makeGuess(guess)

            _           <- gamePlayStore.remove(gameId).whenA(guessResult.gameIsFinished)
          } yield guessResult
      }
    }
}