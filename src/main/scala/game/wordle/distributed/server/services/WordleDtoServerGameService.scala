package game.wordle.distributed.server.services

import cats.effect.implicits.genConcurrentOps_
import cats.effect.kernel.Concurrent
import cats.{Applicative, ApplicativeThrow, Functor, MonadThrow}
import cats.implicits.{catsSyntaxApplicativeId, catsSyntaxMonadErrorRethrow, toFlatMapOps, toFunctorOps}
import engine.core.domain.result.{GameResult, GuessResult}
import engine.core.services.{GamePlay, GameService}
import engine.feedback.domain.result.GuessResultWithFeedback
import game.common.distributed.server.services.DtoServerGameService.Error
import game.common.distributed.codecs.circe.{FeedbackDto, GuessResultDto, GuessResultStatusDto}
import game.common.distributed.services.{GamePlayCodec, GameServiceCodec}
import game.wordle.distributed.dto.WordleSettingsDto
import game.wordle.domain.{Guess, Parser, ValidationParams, WordleSettings}
import cats.syntax.either._
import game.wordle.common.Validations
import game.wordle.services.ValidationParamsService

import scala.util.control.NoStackTrace

object WordleDtoServerGameService {
  // TODO Можно сделать эту ошибку общей наверное. Отнести в Validations
  object Codec {
    // TODO Сеттинги нужно парсеру добавлять. Что конечно не очень :). Получаются кодеки, которые раньше были имплиситными, а теперь зависят от ValidationParamsService
    // И тут нужно что-то придумать.
    // Возможно, есть смысл реализовать парсеры прямо здесь?
    // По сути, реализация этого класса, это и есть реализация кодеков, я думаю.
    def make[F[_]: Concurrent](validationParamsService: ValidationParamsService[F]) = {
      validationParamsService.getSupportedLanguages
        .memoize
        .map { supportedLanguagesF =>
          new GameServiceCodec[F, WordleSettings, Guess, GuessResultWithFeedback[GuessResult[Guess], List[String]], WordleSettingsDto, String, GuessResultWithFeedback[GuessResultDto[String], FeedbackDto[List[String]]]] {
            def encodeSettings(settingsDto: WordleSettingsDto): F[WordleSettings] =
              supportedLanguagesF.map { supportedLanguages =>
                Validations.isSupportedLanguage(supportedLanguages, settingsDto.language).map { language =>
                  WordleSettings(language, settingsDto.maxNumberOfAttempts)
                }
              }
              .map(_.leftMap(Error.ValidationFailure))
              .rethrow

            def makeGamePlayCodec(
              srcSettings: WordleSettings,
              dstSettings: WordleSettingsDto
            ): F[GamePlayCodec[F, Guess, GuessResultWithFeedback[GuessResult[Guess], List[String]], String, GuessResultWithFeedback[GuessResultDto[String], FeedbackDto[List[String]]]]] =
              new GamePlayCodec[F, Guess, GuessResultWithFeedback[GuessResult[Guess], List[String]], String, GuessResultWithFeedback[GuessResultDto[String], FeedbackDto[List[String]]]] {
                def encodeGuess(guess: String): F[Guess] =
                  validationParamsService.getValidationParams(srcSettings.language)
                    .map { params =>
                      Guess
                        .make(params, guess)
                        .leftMap(Error.ValidationFailure)
                    }
                    .rethrow

                def decodeResult(result: GuessResultWithFeedback[GuessResult[Guess], List[String]]): F[GuessResultWithFeedback[GuessResultDto[String], FeedbackDto[List[String]]]] = {
                  val resultDto =
                    result.guessResult match {
                      case GuessResult.AttemptsAvailable => GuessResultDto(GuessResultStatusDto.AttemptsAvailable, None)
                      case GuessResult.GameFinished(gameResult) => gameResult match {
                        case GameResult.Won => GuessResultDto(GuessResultStatusDto.Won, None)
                        case GameResult.Lost(secret) => GuessResultDto(GuessResultStatusDto.Lost, Some(secret.value))
                      }
                    }
                  val fbDto = FeedbackDto(result.feedback)
                  GuessResultWithFeedback(resultDto, fbDto).pure[F]
                }
              }
                .pure[F]
          }
        }
    }
  }
}