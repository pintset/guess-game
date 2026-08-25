package game.number.distributed.server.service

import cats._
import cats.arrow.FunctionK
import cats.data.StateT
import cats.implicits._
import cats.effect._
import cats.effect.std.{Queue, Semaphore}
import cats.mtl.Stateful
import engine.core.domain.GuessResult
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core.GamePlay.GamePlayState
import engine.service.core.{GamePlay, GameSecretGenerator, GameService, GameSettings, GameStatus, GameTerminal}
import game.number.distributed.{GuessCodec, ResultCodec, SettingsCodec}
import game.number.standalone.model.domain.GuessNumberGameSettings
import game.number.standalone.service.NumberGameSecretGenerator

import java.time.Instant
import scala.concurrent.duration.DurationInt
import scala.jdk.DurationConverters.ScalaDurationOps
import scala.util.control.NoStackTrace

object GameTerminal {
  def make[F[_], Guess, GuessResult](guessQueue: Queue[F, Guess], guessResultQueue: Queue[F, GuessResult]): GameTerminal[F, Guess, GuessResult] = new GameTerminal[F, Guess, GuessResult] {
    override def getNextGuess: F[Guess] =
      guessQueue.take

    // TODO Тут ещё можно через эффект (через State) замутить
    // Тут у меня сервер шлёт респонз по сути. Попробовать это прооптимизировать без очереди
    override def showGuessResult(guessResult: GuessResult): F[Unit] =
      guessResultQueue.offer(guessResult)
  }
}

object GameSettings {
  def make[F[_]: Applicative, S](settings: S): GameSettings[F, S] = new GameSettings[F, S] {
    def getSettings: F[S] = settings.pure[F]
  }
}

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

object ServerGameService {
  case class ValidationError(message: String) extends NoStackTrace
  case object ConcurrentRequestError extends NoStackTrace

  def make[F[_]: MonadThrow: Temporal, S, G, R, DS, DG, DR](gameService: GameService[F, S, G, R])(implicit
    sCodec: SettingsCodec[S, DS],
    gCodec: GuessCodec[S, G, DG],
    rCodec: ResultCodec[S, R, DR]
  ): GameService[F, DS, DG, DR] = new GameService[F, DS, DG, DR] {
    def createGame(settingsDto: DS): F[GamePlay[F, DG, DR]] =
      sCodec.toDomain(settingsDto) match {
        case Left(err) => MonadThrow[F].raiseError(ValidationError(err))
        case Right(settings) =>
          gameService.createGame(settings)
            .flatMap { gamePlay =>
              Semaphore[F](1).map { s =>
                new GamePlay[F, DG, DR] {
                  def makeGuess(guessDto: DG): F[DR] =
                    s.tryPermit.use { permitAcquired =>
                      if (permitAcquired)
                        gCodec.toDomain(settings, guessDto) match {
                          case Left(err) => MonadThrow[F].raiseError(ValidationError(err))
                          // case Right(guess) => gamePlay.makeGuess(guess).map(rCodec.toDto)
                          case Right(guess) => Temporal[F].sleep(3.seconds) >> gamePlay.makeGuess(guess).map(rCodec.toDto)
                        }
                      else
                        ConcurrentRequestError.raiseError[F, DR]
                    }
                }
              }
            }
      }
  }
}

final case class ServerGuessGameApp[F[_], G, R](guessQueue: Queue[F, G], guessResultQueue: Queue[F, R], run: F[R])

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