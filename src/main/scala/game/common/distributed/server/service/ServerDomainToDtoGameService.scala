package game.common.distributed.server.service

import cats._
import cats.effect.std.Queue
import cats.implicits._
import engine.core.services.{GamePlay, GameService, GameTerminal}
import game.common.distributed.{GuessCodec, ResultCodec, SettingsCodec}

import scala.util.control.NoStackTrace

//object GameTerminal {
//  def make[F[_], Guess, GuessResult](guessQueue: Queue[F, Guess], guessResultQueue: Queue[F, GuessResult]): GameTerminal[F, Guess, GuessResult] = new GameTerminal[F, Guess, GuessResult] {
//    override def getNextGuess: F[Guess] =
//      guessQueue.take
//
//    // TODO Тут ещё можно через эффект (через State) замутить
//    // Тут у меня сервер шлёт респонз по сути. Попробовать это прооптимизировать без очереди
//    override def showGuessResult(guessResult: GuessResult): F[Unit] =
//      guessResultQueue.offer(guessResult)
//  }
//}

//object ServerGameService {
//  case class ValidationError(message: String) extends NoStackTrace
//  val TimeOutDurationInSeconds = 5.minutes.toSeconds
//
//  // TODO Можно кстати разделить функционал при желании. Сделать время отдельно. Т.е. сделать ещё один декоратор над сервисом.
//
//  def make[F[_]: MonadThrow: Ref.Make: Clock, S, G, R, DS, DG, DR](gameService: GameService[F, S, G, R])(implicit
//    sCodec: SettingsCodec[S, DS],
//    gCodec: GuessCodec[S, G, DG],
//    rCodec: ResultCodec[S, R, DR]
//  ): GameService[F, DS, DG, DR] = new GameService[F, DS, DG, DR] {
//    def createGame(settingsDto: DS): F[GamePlay[F, DG, DR]] =
//      sCodec.toDomain(settingsDto) match {
//        case Left(err) => MonadThrow[F].raiseError(ValidationError(err))
//        case Right(settings) =>
//          gameService.createGame(settings)
//            .flatMap { gamePlay =>
//              Clock[F].realTimeInstant.flatMap { now =>
//                Ref.of[F, Instant](now.plusSeconds(TimeOutDurationInSeconds)).map { removeAtRef =>
//                  new GamePlay[F, DG, DR] {
//                    def makeGuess(guessDto: DG): F[DR] =
//                      gCodec.toDomain(settings, guessDto) match {
//                        case Left(err) => MonadThrow[F].raiseError(ValidationError(err))
//                        case Right(guess) =>
//                          gamePlay.makeGuess(guess).map(rCodec.toDto).flatTap(_ =>
//                            Clock[F].realTimeInstant.flatMap { now =>
//                              removeAtRef.set(now.plusSeconds(TimeOutDurationInSeconds))
//                            }
//                          )
//                      }
//                  }
//                }
//              }
//            }
//      }
//  }
//}

//object ServerGameService {
//  case class ValidationError(message: String) extends NoStackTrace
//
//  def make[F[_]: MonadThrow, S, G, R, DS, DG, DR](gameService: GameService[F, S, G, R])(implicit
//    sCodec: SettingsCodec[S, DS],
//    gCodec: GuessCodec[S, G, DG],
//    rCodec: ResultCodec[S, R, DR]
//  ): GameService[F, DS, DG, DR] = new GameService[F, DS, DG, DR] {
//    def createGame(settingsDto: DS): F[GamePlay[F, DG, DR]] =
//      sCodec.toDomain(settingsDto).leftMap(ValidationError).liftTo[F]
//        .flatMap { settings =>
//          gameService.createGame(settings)
//            .map { gamePlay =>
//              new GamePlay[F, DG, DR] {
//                def makeGuess(guessDto: DG): F[DR] =
//                  gCodec.toDomain(settings, guessDto).leftMap(ValidationError).liftTo[F]
//                    .flatMap(guess => gamePlay.makeGuess(guess).map(rCodec.toDto))
//              }
//            }
//        }
//  }
//}

// TODO Это по большей части не ServerGameService, а скорее DTO => Domain => DTO GameService Adapter для Standalone service (Business Logic)
// И это больше похоже на адаптер, хочется писать его через точку.
// GameService[F, S, G, R] => GameService[F, TS, TG, TR]
// TG means (Data) Transfer Guess
object ServerDomainToDtoGameService {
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

// final case class ServerGuessGameApp[F[_], G, R](guessQueue: Queue[F, G], guessResultQueue: Queue[F, R], run: F[R])

//object ServerGameAppBuilder {
//  def functionK[F[_]: Applicative, G] = new FunctionK[F, HasGamePlayState[F, G, *]] {
//    def apply[A](fa: F[A]): StateT[F, GamePlayState[G], A] =
//      StateT.liftF(fa)
//  }
//
//  def make[F[_]: Async, S, G, R: GameStatus](serviceBuilder: S => GameService[StateT[F, GamePlayState[G], *], G, R]) = new GameAppBuilder[F, S, G, R] {
//    def creatGameApp(settings: S): F[ServerGuessGameApp[F, G, R]] =
//        for {
//          guessQueue <- Queue.synchronous[F, G]
//          guessQueueS: Queue[StateT[F, GamePlayState[G], *], G] = guessQueue.mapK(functionK)
//          guessResultQueue <- Queue.synchronous[F, R]
//          guessResultQueueS: Queue[StateT[F, GamePlayState[G], *], R] = guessResultQueue.mapK(functionK)
//        } yield ServerGuessGameApp(
//          guessQueue,
//          guessResultQueue,
//          HttpServerGameApp.make(serviceBuilder(settings), guessQueueS, guessResultQueueS).run.runA(GamePlayState.initial)
//        )
//  }
//}