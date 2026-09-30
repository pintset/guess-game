package game.number.services

import cats.MonadThrow
import cats.syntax.either._
import engine.core.services.GuessParser
import game.number.domain.{Guess, NumberGameSettings}

object NumberGameGuessParser {
  def make[F[_]: MonadThrow](numberGameSettings: NumberGameSettings): GuessParser[F, Guess] = s =>
    Guess
      .parse(s, numberGameSettings)
      .leftMap(s => new IllegalArgumentException(s))
      .liftTo[F]
}