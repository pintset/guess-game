package game.number.distributed.server

import cats._
import cats.arrow.FunctionK
import cats.data.{IndexedStateT, StateT}
import cats.implicits._
import cats.effect._
import cats.effect.implicits._
import cats.effect.std.Queue
import cats.mtl.Stateful
import engine.core.{GuessGameApp, domain}
import engine.service.core.GamePlay.GamePlayState
import engine.service.core.GameSession.GameSessionState
import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
import io.circe.{Decoder, Encoder}
import org.http4s.HttpRoutes
import org.http4s.dsl.Http4sDsl
import cats.effect.kernel.Concurrent
import engine.core.domain.GameId
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core.{GameContext, GamePlay, GameSecretGenerator, GameStatus}
import engine.service.feedback.GuessAnalyzer
import game.number.distributed.server.service._
import game.number.standalone.app.Configuration
import game.number.standalone.app.Configuration.{DefaultGameService, DefaultGameWithFeedbackService}
import game.number.standalone.service.{NumberGameGuessAnalyzer, NumberGameSecretGenerator}
import org.http4s.circe.CirceEntityCodec._
import io.circe.generic.auto._

import java.util.UUID

//
//object Http {
//  def functionK[F[_]: Applicative, G] = new FunctionK[F, StateT[F, GamePlayState[G], *]] {
//    def apply[A](fa: F[A]): StateT[F, GamePlayState[G], A] =
//      StateT.liftF(fa)
//  }
//
//  def appMaker[F[_]: Sync, S, G: Eq, FB](
//    secretGenerator: GameSecretGenerator[F, S, G],
//    guessAnalyzer: GuessAnalyzer[G, FB],
//    settings: S,
//    guessQueue: Queue[F, G],
//    guessResultQueue: Queue[F, GuessResultWithFeedback[domain.GuessResult[G], FB]]) = {
//
//    // 1. mapK, functionK (guessGameEngine)
//    val secretGeneratorS = new GameSecretGenerator[StateT[F, GamePlayState[G], *], S, G] {
//      def generateSecret(settings: S): StateT[F, GamePlayState[G], G] =
//        StateT.liftF(secretGenerator.generateSecret(settings))
//    }
//
//    // Вот эта штука сразу же порождает domain.GuessResult[G]. Поэтому в чистом R, к сожалению, смысла нет
//    // чтобы был тут чистый какой-то тип, оно должно порождать R (добавь type annotation чтобы это увидеть)
//    val gameService = DefaultGameService.make(secretGeneratorS)
//
//    // 2. guessGameEngineWithFeedback (здесь ещё подключается GameContext. Тоже фиксированный)
//    val gameWithFeedbackService = DefaultGameWithFeedbackService.make(gameService, guessAnalyzer)
//
//    // 3. app
//    val guessQueueS: Queue[StateT[F, GamePlayState[G], *], G] = guessQueue.mapK(functionK)
//    val guessResultQueueS: Queue[StateT[F, GamePlayState[G], *], GuessResultWithFeedback[domain.GuessResult[G], FB]] = guessResultQueue.mapK(functionK)
//
//    HttpServerGameApp.make(settings, gameWithFeedbackService, guessQueueS, guessResultQueueS)
//  }
//
//  final case class GuessRequest[A](gameId: GameId, guess: A)
//
//  // TODO Можно добавлять дополнительный endpoint feedback и хранить для него последнее значение, которое с сервера можно
//  // TODO В чём проблема? Проблема в том что мне неудобно будет удалять интанс игры. Его нужно удалять только после того как заберут feedback
//  // TODO А его в некоторых случаях вообще могут никогда не забрать.
//  // Routes, по идее, нужно переписать на R. Чтобы вместо GuessResultWithFeedback[domain.GuessResult[G], FB] был R
//  def make[F[_]: Async: Stateful[*[_], GameSessionState[GameAppQueues[F, G, GuessResultWithFeedback[domain.GuessResult[G], FB]]]], S: Decoder, G: Eq: Decoder, FB](
//    secretGenerator: GameSecretGenerator[F, S, G],
//    guessAnalyzer: GuessAnalyzer[G, FB])(
//    implicit responseEncoder: Encoder[GuessResultWithFeedback[domain.GuessResult[G], FB]]
//  ): HttpRoutes[F] = {
//    val dsl = new Http4sDsl[F] {}
//    import dsl._
//
//    HttpRoutes.of[F] {
//      case req @ POST -> Root / "guess" =>
//        for {
//          guessRequestBody <- req.as[GuessRequest[G]]
//          stateWithQueues <- Stateful[F, GameSessionState[GameAppQueues[F, G, GuessResultWithFeedback[domain.GuessResult[G], FB]]]].get
//          gameQueues = stateWithQueues.getGame(guessRequestBody.gameId)
//
//          // TODO Use tryOffer later. In case it fails, return server error
//          _ <- gameQueues.guessQueue.offer(guessRequestBody.guess)
//          guessResult <- gameQueues.guessResultQueue.take
//          response <- Ok(guessResult)
//        } yield response
//
//      case req @ POST -> Root / "start" =>
//        for {
//          settings <- req.as[S]
//
//          gameId <- Async[F].delay(GameId(UUID.randomUUID()))
//          guessQueue <- Queue.synchronous[F, G]
//          guessResultQueue <- Queue.synchronous[F, GuessResultWithFeedback[domain.GuessResult[G], FB]]
//
//          // У меня тут игра создаётся на id. Поэтому, в дальнейшем, мне понадобится фабрика,
//          // которая умеет строить по gameId. И расширяться до feedback будет именно вот эта фабрика
//          gameAppQueues = GameAppQueues(guessQueue, guessResultQueue)
//
//          // Вот это стейтфул отношения к игре не имеет. Он нужен исключительно для того, чтобы хранить сами очереди
//          // тут можно вместо очередей, хранить ref на саму игру. Это если очереди будут внутри игры.
//          _ <- Stateful[F, GameSessionState[GameAppQueues[F, G, GuessResultWithFeedback[domain.GuessResult[G], FB]]]].modify(games =>
//            games.updateGame(gameId, gameAppQueues)
//          )
//
//          gamePlayState = GamePlayState.initial[G]
//
//          gameProcess =
//            appMaker(secretGenerator, guessAnalyzer, settings, guessQueue, guessResultQueue).run
//
//          gameFiber <- gameProcess.runA(gamePlayState).start
//
//          response <- Created(gameId)
//        } yield response
//    }
//  }
//}

object Http {
  // TODO По хорошему сеттинги тоже нужно сделать частью стейта, только она read only. Сейчас я просто храню
  // инстанс игры исключительно ради того, что в ней хранятся сеттинги. А так, мне бы хватило лишь
  // одного инстанса для всех игр.
  final case class GameAppState[F[_], G, R](
    gamePlayState: GamePlayState[G],
    gamePlay: GamePlay[StateT[F, GamePlayState[G], *], G, R]
  )

  final case class GuessRequest[A](gameId: GameId, guess: A)

  // TODO Можно добавлять дополнительный endpoint feedback и хранить для него последнее значение, которое с сервера можно
  // TODO В чём проблема? Проблема в том что мне неудобно будет удалять интанс игры. Его нужно удалять только после того как заберут feedback
  // TODO А его в некоторых случаях вообще могут никогда не забрать.
  // Routes, по идее, нужно переписать на R. Чтобы вместо GuessResultWithFeedback[domain.GuessResult[G], FB] был R
  def make[F[_]: Async: Stateful[*[_], GameSessionState[GameAppState[F, G, R]]], S: Decoder, G: Decoder, R: Encoder](gameService: ServerGameService[StateT[F, GamePlayState[G], *], S, G, R]): HttpRoutes[F] = {
    val dsl = new Http4sDsl[F] {}
    import dsl._

    HttpRoutes.of[F] {
      case req @ POST -> Root / "guess" =>
        for {
          guessRequestBody <- req.as[GuessRequest[G]]
          gamePlays <- Stateful[F, GameSessionState[GameAppState[F, G, R]]].get // modify/update

          gamePlayWithState = gamePlays.getGame(guessRequestBody.gameId)
          gamePlay = gamePlayWithState.gamePlay
          gameState = gamePlayWithState.gamePlayState

          guessResult <- gamePlay.makeGuess(guessRequestBody.guess).run(gameState)

          _ <- Stateful[F, GameSessionState[GameAppState[F, G, R]]].modify(games =>
            games.updateGame(guessRequestBody.gameId, gamePlayWithState.copy(gamePlayState = guessResult._1))
          )

          response <- Ok(guessResult._2)
        } yield response

      case req @ POST -> Root / "start" =>
        for {
          settings <- req.as[S]

          gameId <- Async[F].delay(GameId(UUID.randomUUID()))
          gamePlay <- gameService.createGame(settings).runA(GamePlayState.initial) // Ugly

          // Вот это стейтфул отношения к игре не имеет. Он нужен исключительно для того, чтобы хранить сами очереди
          // тут можно вместо очередей, хранить ref на саму игру. Это если очереди будут внутри игры.
          _ <- Stateful[F, GameSessionState[GameAppState[F, G, R]]].modify(games =>
            games.updateGame(gameId, GameAppState(GamePlayState.initial, gamePlay))
          )

          response <- Created(gameId)
        } yield response
    }
  }
}