package game.number.standalone.service

import cats.MonadThrow
import engine.service.core.GuessParser
import game.number.standalone.model.domain.{Guess, GuessNumberGameSettings}
import cats.syntax.either._

object NumberGameGuessParser {
  def make[F[_]: MonadThrow](guessNumberGameSettings: GuessNumberGameSettings): GuessParser[F, Guess] = s =>
    Guess
      .parse(s, guessNumberGameSettings)
      .leftMap(s => new IllegalArgumentException(s))
      .liftTo[F]
}