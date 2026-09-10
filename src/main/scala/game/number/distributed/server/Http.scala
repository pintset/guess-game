package game.number.distributed.server

import cats.MonadThrow
import cats.implicits._
import cats.effect._
import engine.core.domain
import io.circe.{Codec, Decoder, Encoder}
import org.http4s.{HttpRoutes, Request, Response}
import org.http4s.dsl.Http4sDsl
import game.number.distributed.client.GuessGameApi
import game.number.distributed.server.service._
import org.http4s.circe.CirceEntityCodec._
import org.http4s.circe.{JsonDecoder, toMessageSyntax}
import game.number.distributed.codecs._
import game.number.distributed.domain.GameId
import game.number.distributed.server.service.ServerGameService.ValidationError
import game.number.distributed.server.service.ServerGuessGameApi.{ConcurrentRequestError, ServerIsFullError}
import io.circe.generic.semiauto.deriveCodec

import java.util.UUID
import scala.util.control.NoStackTrace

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
  final case class GuessRequest[A](gameId: UUID, guess: A)

  final case class ErrorResponse(error: String)
  object ErrorResponse {
    implicit val codec: Codec[ErrorResponse] = deriveCodec
  }

  object GuessRequest {
    import io.circe.generic.semiauto._
    implicit def guessRequestDecoder[A: Decoder]: Decoder[GuessRequest[A]] = deriveDecoder[GuessRequest[A]]
  }

  implicit class RequestDecoder[F[_]: JsonDecoder: MonadThrow](req: Request[F]) extends Http4sDsl[F] {
    def parse[A: Decoder](processRequest: A => F[Response[F]]): F[Response[F]] =
      req.asJsonDecode[A].attempt.flatMap {
        case Right(parsedRequest) => processRequest(parsedRequest)
        case Left(e) =>
          Option(e.getCause) match {
            case Some(cause) => BadRequest(ErrorResponse(cause.getMessage))
            case _ => UnprocessableEntity()
          }
      }
  }

  def make[F[_]: Async, S: Decoder, G: Decoder, R: Encoder](guessGameApi: GuessGameApi[F, S, G, R]): HttpRoutes[F] = {
    val dsl = new Http4sDsl[F] {}
    import dsl._

    HttpRoutes.of[F] {
      case req @ POST -> Root / "guess" =>
        req.parse[GuessRequest[G]] { req =>
          guessGameApi.guess(GameId(req.gameId), req.guess)
            // .flatTap(_ => ValidationError("Some error1\nSomeError2").raiseError[F, R])
            // .flatTap(_ => throw new IllegalArgumentException("Boo Boo Boo"))
            .flatMap(Ok(_))
            .handleErrorWith {
              // TODO У меня тут зависимость на валидацию и ошибки. GameNotFound ок, что делать с валидацией пока не ясно
              // В идеале нужно что-то общее. Т.е. нужно создать что-то вроде BadRequestError. И от неё наследоваться.
              // Хотя NotFound и BadRequest не то же самое. Подумать.
              case BusinessError.GameNotFound(gameId) => NotFound(ErrorResponse(s"Game with id ${gameId.uuid} does not exist."))
              case ValidationError(err) => BadRequest(ErrorResponse(err))
              case ConcurrentRequestError => Conflict(ErrorResponse(s"The previous guess processing is still in progress. Submit your guesses one at a time."))
            }
//            .handleErrorWith {
//              ex => InternalServerError(ex.getMessage)
//            }
        }

      case req @ POST -> Root / "start" =>
        req.parse[S] { settings =>
          guessGameApi.startGame(settings)
            .flatMap(Created(_))
            .handleErrorWith {
              case ServerIsFullError => ServiceUnavailable(s"Max games capacity reached. Try again later.")
            }
        }
    }
  }
}