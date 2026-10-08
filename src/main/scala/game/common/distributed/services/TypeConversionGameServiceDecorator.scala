package game.common.distributed.services

import cats.Monad
import cats.implicits.{toFlatMapOps, toFunctorOps}
import engine.core.services.{GamePlay, GameService}

trait GamePlayCodec[F[_], SG, SR, DG, DR] {
  def encodeGuess(guess: DG): F[SG]
  def decodeResult(result: SR): F[DR]
}

trait GameServiceCodec[F[_], SS, SG, SR, DS, DG, DR] {
  def encodeSettings(settings: DS): F[SS]
  def makeGamePlayCodec(srcSettings: SS, dstSettings: DS): F[GamePlayCodec[F, SG, SR, DG, DR]]
}

object TypeConversionGameServiceDecorator {
  def make[F[_]: Monad, SS, SG, SR, DS, DG, DR](
    srcService: GameService[F, SS, SG, SR],
    gameServiceCodec: GameServiceCodec[F, SS, SG, SR, DS, DG, DR]
  ): GameService[F, DS, DG, DR] =
    new GameService[F, DS, DG, DR] {
      def createGame(settings: DS): F[GamePlay[F, DG, DR]] =
        for {
          srcSettings    <- gameServiceCodec.encodeSettings(settings)
          srcGamePlay    <- srcService.createGame(srcSettings)
          gamePlayCodec  <- gameServiceCodec.makeGamePlayCodec(srcSettings, settings)
        } yield new GamePlay[F, DG, DR] {
          def makeGuess(guess: DG): F[DR] =
            for {
              srcGuess  <- gamePlayCodec.encodeGuess(guess)
              srcResult <- srcGamePlay.makeGuess(srcGuess)
              dstResult <- gamePlayCodec.decodeResult(srcResult)
            } yield dstResult
        }
    }

  implicit class GameServiceOps[F[_], S, G, R](private val gameService: GameService[F, S, G, R]) extends AnyVal {
    def mapTypes[DS, DG, DR](
      codec: GameServiceCodec[F, S, G, R, DS, DG, DR]
    )(implicit F: Monad[F]): GameService[F, DS, DG, DR] =
      make(gameService, codec)
  }
}