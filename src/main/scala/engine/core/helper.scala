package engine.core

import cats.mtl.Ask

object helper {
  type HasAnswer[F[_], Guess] = Ask[F, Guess]
}
