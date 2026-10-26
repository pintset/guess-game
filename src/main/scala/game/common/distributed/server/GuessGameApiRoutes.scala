package game.common.distributed.server

import cats.MonadThrow
import cats.effect._
import cats.implicits._
import engine.core.domain.{GameStatus, ValidationFailure}
import engine.core.services.GameService
import game.common.distributed.codecs.circe.gameIdCodec
import game.common.distributed.codecs.circe.guessRequestDecoder
import game.common.distributed.dto.{GameId, GuessRequest}
import game.common.distributed.server.services.{GuardedGuessGameApi, ServerGuessGameApi}
import game.common.distributed.server.services.GuardedGuessGameApi.GuessGameApiOps
import game.common.distributed.services.GuessGameApi
import io.circe.generic.semiauto.deriveCodec
import io.circe.syntax.EncoderOps
import io.circe.{Codec, Decoder, Encoder}
import org.http4s.circe.CirceEntityCodec._
import org.http4s.circe.{JsonDecoder, toMessageSyntax}
import org.http4s.dsl.Http4sDsl
import org.http4s.server.websocket.WebSocketBuilder2
import org.http4s.{HttpRoutes, Request, Response, Status}
import org.http4s.implicits.http4sKleisliResponseSyntaxOptionT

object GuessGameApiRoutes {
  final case class ErrorResponse(error: String)

  object ErrorResponse {
    implicit val codec: Codec[ErrorResponse] = deriveCodec

    def from(err: Throwable): ErrorResponse = {
      val msg =
        err match {
          case ValidationFailure(msg) =>
            msg
          case ServerGuessGameApi.Error.ServerIsFull =>
            "Max games capacity reached. Try again later."
          case ServerGuessGameApi.Error.GameNotFound(gameId) =>
            s"Game with id ${gameId.uuid} does not exist."
          case GuardedGuessGameApi.Error.ConcurrentGuessRequest =>
            "The previous guess processing is still in progress. Submit your guesses one at a time."
          case other =>
            Option(other.getMessage).getOrElse(other.getClass.getSimpleName)
        }
      ErrorResponse(msg)
    }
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

  def make[F[_]: Concurrent, S: Decoder, G: Decoder, R: Encoder](
    guessGameApi: GuessGameApi[F, S, G, R])(
    // errorHandler: PartialFunction[Throwable, F[Response[F]]]
    errorHandler: PartialFunction[Throwable, Response[F]]
  ): HttpRoutes[F] = {
    val dsl = new Http4sDsl[F] {}
    import dsl._

//    HttpRoutes.of[F] {
//      case req @ POST -> Root / "guess" =>
//        req.parse[GuessRequest[G]] { req =>
//          guessGameApi.guess(GameId(req.gameId), req.guess)
//            .flatMap(Ok(_))
//            .handleErrorWith {
//              case err @ ValidationFailure(_) =>
//                BadRequest(ErrorResponse.from(err))
//              case err @ ServerGuessGameApi.Error.GameNotFound(_) =>
//                NotFound(ErrorResponse.from(err))
//              case err @GuardedGuessGameApi.Error.ConcurrentGuessRequest =>
//                Conflict(ErrorResponse.from(err))
//            }
//        }
//
//      case req @ POST -> Root / "start" =>
//        req.parse[S] { settings =>
//          guessGameApi.startGame(settings)
//            .flatMap(Created(_))
//            .handleErrorWith {
//              case err @ ServerGuessGameApi.Error.ServerIsFull =>
//                ServiceUnavailable(ErrorResponse.from(err))
//            }
//        }
//    }

//    def handleWith(fa: F[Response[F]]): F[Response[F]] =
//      fa.handleErrorWith { err =>
//        errorHandler.applyOrElse(err, (e: Throwable) => e.raiseError[F, Response[F]])
//      }

//    HttpRoutes.of[F] {
//      case req @ POST -> Root / "guess" =>
//        req.parse[GuessRequest[G]] { req =>
//          handleWith {
//            guessGameApi.guess(GameId(req.gameId), req.guess).flatMap(Ok(_))
//          }
//        }
//
//      case req @ POST -> Root / "start" =>
//        req.parse[S] { settings =>
//          handleWith {
//            guessGameApi.startGame(settings).flatMap(Created(_))
//          }
//        }
//    }

    HttpRoutes.of[F] {
      case req @ POST -> Root / "guess" =>
        req.parse[GuessRequest[G]] { req =>
          guessGameApi.guess(GameId(req.gameId), req.guess).flatMap(Ok(_))
            .handleError(errorHandler)
        }

      case req @ POST -> Root / "start" =>
        req.parse[S] { settings =>
          guessGameApi.startGame(settings).flatMap(Created(_))
            .handleError(errorHandler)
        }
    }
  }

  object GuessGameApi {
    def default[F[_] : Async, S, G, R: GameStatus](
      gameService: GameService[F, S, G, R]
    ): Resource[F, GuessGameApi[F, S, G, R]] =
      ServerGuessGameApi.make[F, S, G, R](gameService) >>= { guessGameApi =>
        Resource.eval(guessGameApi.guarded)
      }
  }

  // TODO Try to optmize this somehow?
  // Придумать, что называть make, а что называть default. Что общее, а что как бы собрано из общего. Может другие названия придумать.
  // Сделать какой-то обработчик на самом верхнем уровне — fatal error (на уровне приложения, если вообще ничего не отловили). Но у меня нет логов
  def default[F[_]: Async, S: Decoder, G: Decoder, R: Encoder: GameStatus](
    gameService: GameService[F, S, G, R]
  ): Resource[F, WebSocketBuilder2[F] => HttpRoutes[F]] =
    GuessGameApi.default(gameService).map { guessGameApi =>
      val dsl = new Http4sDsl[F] {}
      import dsl._

//      val httpRoutes: HttpRoutes[F] = make(guessGameApi) {
//        case err @ ValidationFailure(_) =>
//          BadRequest(ErrorResponse.from(err))
//        case err @ ServerGuessGameApi.Error.GameNotFound(_) =>
//          NotFound(ErrorResponse.from(err))
//        case err @GuardedGuessGameApi.Error.ConcurrentGuessRequest =>
//          Conflict(ErrorResponse.from(err))
//        case err @ ServerGuessGameApi.Error.ServerIsFull =>
//          ServiceUnavailable(ErrorResponse.from(err))
//      }

//      val wsRoutes: WebSocketBuilder2[F] => HttpRoutes[F] = builder => WsGuessGameApiRoutes.make(guessGameApi, builder) {
//        case err @ ValidationFailure(_) =>
//          ErrorResponse.from(err).asJson.toString
//        case err @ ServerGuessGameApi.Error.ServerIsFull =>
//          ErrorResponse.from(err).asJson.toString
//        case err @ ServerGuessGameApi.Error.GameNotFound(_) =>
//          ErrorResponse.from(err).asJson.toString
//        case err @ GuardedGuessGameApi.Error.ConcurrentGuessRequest =>
//          ErrorResponse.from(err).asJson.toString
//      }

//      val wsRoutes: WebSocketBuilder2[F] => HttpRoutes[F] = builder => WsGuessGameApiRoutes.make(guessGameApi, builder) {
//        case err @ (ValidationFailure(_)
//                    | ServerGuessGameApi.Error.ServerIsFull
//                    | ServerGuessGameApi.Error.GameNotFound(_)
//                    | GuardedGuessGameApi.Error.ConcurrentGuessRequest) =>
//          ErrorResponse.from(err).asJson.toString
//      }

      val statusHandler: PartialFunction[Throwable, (Throwable, Status)] = {
        case err @ ValidationFailure(_) =>
          (err, Status.BadRequest)
        case err @ ServerGuessGameApi.Error.GameNotFound(_) =>
          (err, Status.NotFound)
        case err @GuardedGuessGameApi.Error.ConcurrentGuessRequest =>
          (err, Status.Conflict)
        case err @ ServerGuessGameApi.Error.ServerIsFull =>
          (err, Status.ServiceUnavailable)
      }

      val handler: PartialFunction[Throwable, (ErrorResponse, Status)] =
        statusHandler.map { case (err, status) =>
          (ErrorResponse.from(err), status)
        }

      val httpHandler: PartialFunction[Throwable, Response[F]] =
        handler.map { case (err, status) => Response[F](status).withEntity(err) }

      val wsHandler: PartialFunction[Throwable, String] =
        handler.map { case (err, _) => err.asJson.toString }

      builder => make(guessGameApi)(httpHandler) <+> WsGuessGameApiRoutes.make(guessGameApi, builder)(wsHandler)
    }
}