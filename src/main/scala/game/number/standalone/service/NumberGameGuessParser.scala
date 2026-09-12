package game.number.standalone.service

import cats.MonadThrow
import engine.service.core.GuessParser
import cats.syntax.either._
import game.number.common.domain.{Guess, GuessNumberGameSettings}

object NumberGameGuessParser {
  def make[F[_]: MonadThrow](guessNumberGameSettings: GuessNumberGameSettings): GuessParser[F, Guess] = s =>
    Guess
      .parse(s, guessNumberGameSettings)
      .leftMap(s => new IllegalArgumentException(s))
      .liftTo[F]
}