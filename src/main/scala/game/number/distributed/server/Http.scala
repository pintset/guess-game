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
import cats.effect.kernel.Concurrent
import engine.core.domain.GameId
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core.{GamePlay, GameSecretGenerator}
import engine.service.feedback.GuessAnalyzer
import game.number.distributed.server.service.HttpServerGameApp.GenericGuessGameWithFeedbackApp
import game.number.distributed.server.service._
import game.number.standalone.app.Configuration
import game.number.standalone.app.Configuration.GenericGuessGameAppWithSpecificContext
import org.http4s.circe.CirceEntityCodec._
import io.circe.generic.auto._

import java.util.UUID

case class GameAppQueues[F[_], G, R](guessQueue: Queue[F, G], guessResultQueue: Queue[F, R])
case class GameAppQueuesWithFeedback[F[_], G, R, FB](baseGameAppQueues: GameAppQueues[F, G, R], guessFeedbackQueue: Queue[F, FB])

object Http {
  def functionK[F[_]: Applicative, G] = new FunctionK[F, StateT[F, GamePlayState[G], *]] {
    def apply[A](fa: F[A]): StateT[F, GamePlayState[G], A] =
      StateT.liftF(fa)
  }

  def appMaker[F[_]: Sync, S, G: Eq](settings: S, secretGenerator: GameSecretGenerator[F, S, G], guessQueue: Queue[F, G], guessResultQueue: Queue[F, domain.GuessResult[G]]) = {
    val guessQueueS: Queue[StateT[F, GamePlayState[G], *], G] = guessQueue.mapK(functionK)
    val guessResultQueueS: Queue[StateT[F, GamePlayState[G], *], domain.GuessResult[G]] = guessResultQueue.mapK(functionK)

    // mapK, functionK
    val secretGeneratorS = new GameSecretGenerator[StateT[F, GamePlayState[G], *], S, G] {
      def generateSecret(settings: S): StateT[F, GamePlayState[G], G] =
        StateT.liftF(secretGenerator.generateSecret(settings))
    }

    HttpServerGameApp.make[StateT[F, GamePlayState[G], *], S, G](settings, secretGeneratorS, guessQueueS, guessResultQueueS)
  }

//  def make[F[_]: Async, S, G: Eq](settings: S, secretGenerator: GameSecretGenerator[F, S, G]) =
//    for {
//      guessQueue <- Queue.synchronous[StateT[F, GamePlayState[G], *], G]
//      guessResultQueue <- Queue.synchronous[StateT[F, GamePlayState[G], *], domain.GuessResult[G]]
//    } yield internalMake(settings, secretGenerator, guessQueue, guessResultQueue)

  final case class GuessRequest[A](gameId: GameId, guess: A)

  // TODO Можно добавлять дополнительный endpoint feedback и хранить для него последнее значение, которое с сервера можно
  // TODO В чём проблема? Проблема в том что мне неудобно будет удалять интанс игры. Его нужно удалять только после того как заберут feedback
  // TODO А его в некоторых случаях вообще могут никогда не забрать.
  def make[F[_]: Async: Stateful[*[_], GameSessionState[GameAppQueues[F, G, domain.GuessResult[G]]]], S: Decoder, G: Eq: Decoder](secretGenerator: GameSecretGenerator[F, S, G])(implicit resultEncoder: Encoder[domain.GuessResult[G]]): HttpRoutes[F] = {
    val dsl = new Http4sDsl[F] {}
    import dsl._

    HttpRoutes.of[F] {
      case req @ POST -> Root / "guess" =>
        for {
          guessRequestBody <- req.as[GuessRequest[G]]
          stateWithQueues <- Stateful[F, GameSessionState[GameAppQueues[F, G, domain.GuessResult[G]]]].get
          gameQueues = stateWithQueues.getGame(guessRequestBody.gameId)

          // TODO Use tryOffer later. In case it fails, return server error
          _ <- gameQueues.guessQueue.offer(guessRequestBody.guess)
          guessResult <- gameQueues.guessResultQueue.take
          response <- Ok(guessResult)
        } yield response

      case req @ POST -> Root / "start" =>
        for {
          settings <- req.as[S]

          gameId <- Async[F].delay(GameId(UUID.randomUUID()))
          guessQueue <- Queue.synchronous[F, G]
          guessResultQueue <- Queue.synchronous[F, domain.GuessResult[G]]

          // У меня тут игра создаётся на id. Поэтому, в дальнейшем, мне понадобится фабрика,
          // которая умеет строить по gameId. И расширяться до feedback будет именно вот эта фабрика
          gameAppQueues = GameAppQueues(guessQueue, guessResultQueue)
          _ <- Stateful[F, GameSessionState[GameAppQueues[F, G, domain.GuessResult[G]]]].modify(games =>
            games.updateGame(gameId, gameAppQueues)
          )

          gamePlayState = GamePlayState.initial[G]

          gameProcess =
            appMaker(settings, secretGenerator, guessQueue, guessResultQueue).run

          gameFiber <- gameProcess.runA(gamePlayState).start

          response <- Created(gameId)
        } yield response
    }
  }
}

// Копия того что выше + дополнения необходимые для поддержки feedback
object HttpWithFeedback {
  final case class GuessRequest[A](gameId: GameId, guess: A)

  def appMaker[F[_]: Sync, G, FB](baseApp: GenericGuessGameAppWithSpecificContext[StateT[F, GamePlayState[G], *]] { type Guess = G })(guessAnalyzer: GuessAnalyzer[baseApp.Guess, FB], guessFeedbackQueue: Queue[F, FB]) = {
    val guessFeedbackQueueS: Queue[StateT[F, GamePlayState[baseApp.Guess], *], FB] = guessFeedbackQueue.mapK(Http.functionK)

    GenericGuessGameWithFeedbackApp.make[StateT[F, GamePlayState[baseApp.Guess], *], FB](baseApp)(guessAnalyzer, guessFeedbackQueueS)
  }

  def make[F[_]: Async: Stateful[*[_], GameSessionState[GameAppQueuesWithFeedback[F, G, domain.GuessResult[G], FB]]], S: Decoder, G: Eq: Decoder, FB](
    secretGenerator: GameSecretGenerator[F, S, G],
    guessAnalyzer: GuessAnalyzer[G, FB])(
    implicit responseEncoder: Encoder[GuessResultWithFeedback[domain.GuessResult[G], FB]]
  ): HttpRoutes[F] = {
    val dsl = new Http4sDsl[F] {}
    import dsl._

    HttpRoutes.of[F] {
      case req @ POST -> Root / "guess" =>
        for {
          guessRequestBody <- req.as[GuessRequest[G]]
          stateWithQueues <- Stateful[F, GameSessionState[GameAppQueuesWithFeedback[F, G, domain.GuessResult[G], FB]]].get
          gameQueues = stateWithQueues.getGame(guessRequestBody.gameId)

          // TODO Use tryOffer later. In case it fails, return server error
          _ <- gameQueues.baseGameAppQueues.guessQueue.offer(guessRequestBody.guess)

          guessResult <- gameQueues.baseGameAppQueues.guessResultQueue.take
          feedbackResult <- gameQueues.guessFeedbackQueue.take

          response <- Ok(GuessResultWithFeedback(guessResult, feedbackResult))
        } yield response

      case req @ POST -> Root / "start" =>
        for {
          settings <- req.as[S]

          guessQueue <- Queue.synchronous[F, G]
          guessResultQueue <- Queue.synchronous[F, domain.GuessResult[G]]

          genericGameProcess = Http.appMaker(settings, secretGenerator, guessQueue, guessResultQueue)

          guessFeedbackQueue <- Queue.synchronous[F, FB]
          gameProcess = appMaker(genericGameProcess)(guessAnalyzer, guessFeedbackQueue)

          //////

          gameId <- Async[F].delay(GameId(UUID.randomUUID()))

          gameAppQueues = GameAppQueues(guessQueue, guessResultQueue)
          gameAppQueuesWithFeedback = GameAppQueuesWithFeedback(gameAppQueues, guessFeedbackQueue)
          _ <- Stateful[F, GameSessionState[GameAppQueuesWithFeedback[F, G, domain.GuessResult[G], FB]]].modify(games =>
            games.updateGame(gameId, gameAppQueuesWithFeedback)
          )

          gamePlayState = GamePlayState.initial[G]
          gameFiber <- gameProcess.run.runA(gamePlayState).start

          response <- Created(gameId)
        } yield response
    }
  }
}