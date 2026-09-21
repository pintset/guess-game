package game.number.services

import cats.MonadThrow
import cats.syntax.either._
import engine.core.services.GuessParser
import game.number.domain.{Guess, GuessNumberGameSettings}

object NumberGameGuessParser {
  def make[F[_]: MonadThrow](guessNumberGameSettings: GuessNumberGameSettings): GuessParser[F, Guess] = s =>
    Guess
      .parse(s, guessNumberGameSettings)
      .leftMap(s => new IllegalArgumentException(s))
      .liftTo[F]
}