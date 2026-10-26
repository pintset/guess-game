package game.common.distributed

import java.util.UUID

object dto {
  final case class GameId(uuid: UUID) extends AnyVal
  final case class GuessRequest[A](gameId: UUID, guess: A)

  // WS
  type Message[S, G] = Either[S, GuessRequest[G]]
}