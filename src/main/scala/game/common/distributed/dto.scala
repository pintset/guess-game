package game.common.distributed

import engine.core.domain.ValidationFailure
import game.common.distributed.server.services.{GuardedGuessGameApi, ServerGuessGameApi}

import java.util.UUID

object dto {
  final case class GameId(uuid: UUID) extends AnyVal
  final case class GuessRequest[A](gameId: UUID, guess: A)

  final case class ErrorResponse(error: String)
  object ErrorResponse {
    def from(err: Throwable): ErrorResponse =
      ErrorResponse {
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
      }
  }

  // WS
  type Message[S, G] = Either[S, GuessRequest[G]]
}