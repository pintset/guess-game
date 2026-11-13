package game.common.distributed

import engine.core.domain.ValidationFailure
import game.common.distributed.server.services.{GuardedGuessGameApi, ServerGuessGameApi}
import org.http4s.Status

import java.util.UUID

object dto {
  final case class GameId(uuid: UUID) extends AnyVal
  final case class GuessRequest[A](gameId: UUID, guess: A)

  final case class ErrorResponse(error: String)
  object ErrorResponse {
    def messageFrom(err: Throwable): String =
      err match {
        case ValidationFailure(msg) =>
          msg
        case ServerGuessGameApi.Error.GameNotFound(gameId) =>
          s"Game with id ${gameId.uuid} does not exist."
        case GuardedGuessGameApi.Error.ConcurrentGuessRequest =>
          "The previous guess processing is still in progress. Submit your guesses one at a time."
        case ServerGuessGameApi.Error.ServerIsFull =>
          "Max games capacity reached. Try again later."
        case other =>
          Option(other.getMessage).getOrElse(other.getClass.getSimpleName)
      }

    def from(err: Throwable): ErrorResponse =
      ErrorResponse(messageFrom(err))
  }

  final case class ErrorResponseWithStatus(error: String, statusCode: Status)
  object ErrorResponseWithStatus {
    def from(err: Throwable, status: Status): ErrorResponseWithStatus =
      ErrorResponseWithStatus(
        ErrorResponse.messageFrom(err),
        status
      )
  }

  // WS
  type Message[S, G] = Either[S, GuessRequest[G]]
}