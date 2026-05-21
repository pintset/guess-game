package game.number.distributed.server

import cats._
import cats.arrow.FunctionK
import cats.data.{IndexedStateT, StateT}
import cats.implicits._
import cats.effect._
import cats.effect.implicits._
import cats.effect.std.Queue
import cats.mtl.Stateful
import engine.core.{GuessGameApp, GuessGameWithContextApp, domain}
import engine.service.core.GamePlay.GamePlayState
import engine.service.core.GameSession.GameSessionState
import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
import io.circe.{Decoder, Encoder}
import org.http4s.HttpRoutes
import org.http4s.dsl.Http4sDsl
import org.http4s.circe.CirceEntityCodec._
import io.circe.generic.auto._
import cats.effect.kernel.Concurrent
import engine.core.domain.GameId
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core.GamePlay
import game.number.distributed.server.service.GameApp.{HttpServerGuessGameApp, HttpServerGuessGameAppWithFeedback, MyGuessGameWithContextApp}
import game.number.distributed.server.service._

import java.util.UUID

case class GameAppQueues[F[_], Guess, GuessResult](guessQueue: Queue[F, Guess], guessResultQueue: Queue[F, GuessResult])

object Http {
  type InternalState[F[_], Guess, A] = StateT[F, GamePlayState[Guess], A]

  def appMaker[F[_]: Sync](settings: GuessNumberGameSettings, guessQueue: Queue[F, Int], guessResultQueue: Queue[F, domain.GuessResult[Int]]): HttpServerGuessGameApp[StateT[F, GamePlayState[Int], *]] = {
    val functionK = new FunctionK[F, StateT[F, GamePlayState[Int], *]] {
      def apply[A](fa: F[A]): StateT[F, GamePlayState[Int], A] =
        StateT.liftF(fa)
    }

    val guessQueueS: Queue[StateT[F, GamePlayState[Int], *], Int] = guessQueue.mapK(functionK)
    val guessResultQueueS: Queue[StateT[F, GamePlayState[Int], *], domain.GuessResult[Int]] = guessResultQueue.mapK(functionK)

    new HttpServerGuessGameApp[StateT[F, GamePlayState[Int], *]](settings, guessQueueS, guessResultQueueS)
  }

  final case class GuessRequest[A](gameId: GameId, guess: A)

  def make[F[_]: Async: Stateful[*[_], GameSessionState[GameAppQueues[F, Int, domain.GuessResult[Int]]]]]: HttpRoutes[F] = {
    val dsl = new Http4sDsl[F] {}
    import dsl._

    HttpRoutes.of[F] {
      case req @ POST -> Root / "guess" =>
        for {
          guessRequestBody <- req.as[GuessRequest[Int]]
          stateWithQueues <- Stateful[F, GameSessionState[GameAppQueues[F, Int, domain.GuessResult[Int]]]].get
          gameQueues = stateWithQueues.getGame(guessRequestBody.gameId)

          // TODO Use tryOffer later. In case it fails, return server error
          _ <- gameQueues.guessQueue.offer(guessRequestBody.guess)
          guessResult <- gameQueues.guessResultQueue.take
          response <- Ok(guessResult)
        } yield response

      case req @ POST -> Root / "start" =>
        for {
          settings <- req.as[GuessNumberGameSettings]

          gameId <- Async[F].delay(GameId(UUID.randomUUID()))
          guessQueue <- Queue.synchronous[F, Int]
          guessResultQueue <- Queue.synchronous[F, domain.GuessResult[Int]]

          gameAppQueues = GameAppQueues(guessQueue, guessResultQueue)
          _ <- Stateful[F, GameSessionState[GameAppQueues[F, Int, domain.GuessResult[Int]]]].modify(games =>
            games.updateGame(gameId, gameAppQueues)
          )

          gamePlayState = GamePlayState.initial[Int]

          gameProcess: StateT[F,GamePlayState[Int], MyGuessGameWithContextApp[StateT[F, GamePlayState[Int], *]]#GuessResult] =
            appMaker(settings, guessQueue, guessResultQueue).run

          gameFiber <- gameProcess.runA(gamePlayState).start

          response <- Created(gameId)
        } yield response
    }
  }
}

object HttpWithFeedback {
  type MyFWithParams[F[_], Guess, A] = StateT[F, GamePlayState[Guess], A]
  type MyF[F[_], A] = MyFWithParams[F, Int, A]
  type Feedback = GuessResultWithFeedback[domain.GuessResult[Int], GuessNumberGameFeedback]

  def appMaker[F[_]: Sync](baseApp: HttpServerGuessGameApp[MyF[F, *]])(guessQueue: Queue[F, Int], guessResultQueue: Queue[F, GuessResultWithFeedback[baseApp.GuessResult, GuessNumberGameFeedback]]): HttpServerGuessGameAppWithFeedback[MyF[F, *]] = {
    val functionK = new FunctionK[F, MyF[F, *]] {
      def apply[A](fa: F[A]): MyF[F, A] =
        StateT.liftF(fa)
    }

    val guessQueueS: Queue[MyF[F, *], Int] = guessQueue.mapK(functionK)
    val guessResultQueueS: Queue[MyF[F, *], GuessResultWithFeedback[baseApp.GuessResult, GuessNumberGameFeedback]] = guessResultQueue.mapK(functionK)

    new HttpServerGuessGameAppWithFeedback[MyF[F, *]](baseApp)(guessQueueS, guessResultQueueS)
  }

  final case class GuessRequest[A](gameId: GameId, guess: A)

  def make[F[_]: Async: Stateful[*[_], GameSessionState[GameAppQueues[F, Int, Feedback]]]]: HttpRoutes[F] = {
    val dsl = new Http4sDsl[F] {}
    import dsl._

    HttpRoutes.of[F] {
      case req @ POST -> Root / "guess" =>
        for {
          guessRequestBody <- req.as[GuessRequest[Int]]
          stateWithQueues <- Stateful[F, GameSessionState[GameAppQueues[F, Int, Feedback]]].get
          gameQueues = stateWithQueues.getGame(guessRequestBody.gameId)

          // TODO Use tryOffer later. In case it fails, return server error
          _ <- gameQueues.guessQueue.offer(guessRequestBody.guess)
          guessResult <- gameQueues.guessResultQueue.take
          response <- Ok(guessResult)
        } yield response

      case req @ POST -> Root / "start" =>
        for {
          settings <- req.as[GuessNumberGameSettings]

          guessQueue <- Queue.synchronous[F, Int]
          guessResultQueue <- Queue.synchronous[F, domain.GuessResult[Int]]

          baseGameProcess = Http.appMaker(settings, guessQueue, guessResultQueue)

          //////

          gameId <- Async[F].delay(GameId(UUID.randomUUID()))
          guessResultWithFeedbackQueue <- Queue.synchronous[F, Feedback]

          gameAppQueues = GameAppQueues(guessQueue, guessResultWithFeedbackQueue)
          _ <- Stateful[F, GameSessionState[GameAppQueues[F, Int, Feedback]]].modify(games =>
            games.updateGame(gameId, gameAppQueues)
          )

          gamePlayState = GamePlayState.initial[Int]
          gameProcess = appMaker(baseGameProcess)(guessQueue, guessResultWithFeedbackQueue).run

          gameFiber <- gameProcess.runA(gamePlayState).start

          response <- Created(gameId)
        } yield response
    }
  }
}