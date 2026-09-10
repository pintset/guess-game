package game.number.distributed

import java.util.UUID

object domain {
  final case class GameId(uuid: UUID) extends AnyVal
}
