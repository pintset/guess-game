package game.wordle.services

import cats.effect.Async
import cats.effect.implicits.genConcurrentOps_
import cats.implicits.{catsSyntaxFlatMapOps, toFunctorOps}
import cats.syntax.either._
import engine.core.domain.ValidationFailure
import engine.core.services.GuessParser
import game.wordle.domain.{Guess, WordleSettings}

object WordleGuessParser {
  def make[F[_]: Async](wordProperties: WordPropertiesService[F])(settings: WordleSettings): F[GuessParser[F, Guess]] =
    wordProperties.getWordProperties(settings.language)
      .memoize
      .map { paramsF =>
        new GuessParser[F, Guess] {
          def parse(s: String): F[Guess] =
            paramsF >>= { params =>
              Guess
                .make(params, s.trim.toLowerCase)
                .leftMap(ValidationFailure(_))
                .liftTo[F]
            }
        }
      }
}