package game.wordle.services

import cats.MonadThrow
import cats.effect.{Async, Sync}
import cats.effect.implicits.genConcurrentOps_
import cats.effect.kernel.Concurrent
import cats.implicits.{catsSyntaxFlatMapOps, toFlatMapOps, toFunctorOps}
import cats.syntax.either._
import engine.core.domain.ValidationFailure
import engine.core.services.GuessParser
import fs2.io.file.Files
import game.wordle.domain.{Guess, ValidationParams, WordleSettings}

// TODO Попробовать приписать всё что ты делал в сеттингах сюда
// Т.е. поднять парсер, сделать memoize, и потом парсить.
// Validation params получить прямо из файлов. Но тогда тебе нужен язык. Без языка никак.
// Либо нужно считывать буквально всё.
object WordleGuessParser {
//  def make[F[_]: Async: Files](settings: WordleSettings): F[GuessParser[F, Guess]] =
//    Words.load(settings.language)
//      .map { words =>
//        ValidationParams(
//          words.length,
//          words.alphabet,
//          words.validWords.toSet
//        )
//      }
//      .memoize
//      .map { paramsF =>
//        new GuessParser[F, Guess] {
//          def parse(s: String): F[Guess] =
//            paramsF >>= { params =>
//              Guess
//                .make(params, s)
//                .leftMap(s => new IllegalArgumentException(s))
//                .liftTo[F]
//            }
//        }
//      }

  def make[F[_]: Async](paramsService: ValidationParamsService[F])(settings: WordleSettings): F[GuessParser[F, Guess]] =
    paramsService.getValidationParams(settings.language)
      .memoize
      .map { paramsF =>
        new GuessParser[F, Guess] {
          def parse(s: String): F[Guess] =
            paramsF >>= { params =>
              Guess
                .make(params, s)
                .leftMap(ValidationFailure)
                .liftTo[F]
            }
        }
      }
}