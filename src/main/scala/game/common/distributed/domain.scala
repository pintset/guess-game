package game.common.distributed

import java.util.UUID

object domain {
  final case class GameId(uuid: UUID) extends AnyVal

  // TODO Вынести это отсюда наверное, и положить в одно место с GameId. И кодек там ж создать для GameId
  // Это вообще говоря не домен, а скорее DTO. Но пусть пока тут. Нужно будет видимо выделить ещё и DTO пакет
  final case class GuessRequest[A](gameId: UUID, guess: A)
}
