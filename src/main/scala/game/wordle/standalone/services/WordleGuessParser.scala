package game.wordle.standalone.services

import cats.{Applicative, MonadThrow}
import cats.implicits.catsSyntaxApplicativeId
import engine.core.services.GuessParser
import game.wordle.domain.WordleSettings

object WordleGuessParser {
  def make[F[_]: Applicative](settings: WordleSettings): GuessParser[F, String] = s =>
    s.pure[F]

//    Guess
//      .parse(s, numberGameSettings)
//      .leftMap(s => new IllegalArgumentException(s))
//      .liftTo[F]
}
