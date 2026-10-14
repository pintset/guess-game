package game.wordle.distributed.client.services

import cats.implicits.{catsSyntaxApplicativeId, toFunctorOps}
import cats.{Applicative, Monad}
import engine.core.domain.result.{GameResult, GuessResult}
import engine.core.services.GameService
import engine.feedback.domain.result.GuessResultWithFeedback
import game.common.distributed.codecs.circe.GuessResultStatusDto.{AttemptsAvailable, Lost, Won}
import game.common.distributed.codecs.circe.{FeedbackDto, GuessResultDto, GuessResultStatusDto}
import game.common.distributed.services.{GamePlayCodec, GameServiceCodec}
import game.wordle.distributed.dto.WordleSettingsDto
import game.wordle.domain.{Guess, WordleSettings}
import game.wordle.services.ValidationParamsService

object WordleDomainClientGameService {
  object Codec {
//    def make[F[_]: Applicative] =
//      new GameServiceCodec[F, WordleSettingsDto, String, GuessResultWithFeedback[GuessResultDto[String], FeedbackDto[List[String]]], WordleSettings, Guess, GuessResultWithFeedback[GuessResult[Guess], List[String]]] {
//        def encodeSettings(settings: WordleSettings): F[WordleSettingsDto] =
//          WordleSettingsDto(
//            settings.language,
//            settings.maxNumberOfAttempts
//          ).pure[F]
//
//        def makeGamePlayCodec(
//          srcSettings: WordleSettingsDto,
//          dstSettings: WordleSettings
//        ): F[GamePlayCodec[F, String, GuessResultWithFeedback[GuessResultDto[String], FeedbackDto[List[String]]], Guess, GuessResultWithFeedback[GuessResult[Guess], List[String]]]] =
//          new GamePlayCodec[F, String, GuessResultWithFeedback[GuessResultDto[String], FeedbackDto[List[String]]], Guess, GuessResultWithFeedback[GuessResult[Guess], List[String]]] {
//            def encodeGuess(guess: Guess): F[String] =
//              guess.value.pure[F]
//
//            // TODO На клиенте валидация не нужна никакая вообще. Нигде, ни в каких местах.
//            def decodeResult(resultDto: GuessResultWithFeedback[GuessResultDto[String], FeedbackDto[List[String]]]): F[GuessResultWithFeedback[GuessResult[Guess], List[String]]] = {
//              val result: GuessResult[Guess] =
//                resultDto.guessResult.result match {
//                  case GuessResultStatusDto.AttemptsAvailable => GuessResult.AttemptsAvailable
//                  case GuessResultStatusDto.Won => GuessResult.GameFinished(GameResult.Won)
//                  case GuessResultStatusDto.Lost => GuessResult.GameFinished(GameResult.Lost(Guess.unsafeOf(resultDto.guessResult.secret.get)))
//                }
//              val feedback =
//                resultDto.feedback.feedback
//
//              GuessResultWithFeedback(result, feedback).pure[F]
//            }
//          }
//            .pure[F]
//      }

    def make[F[_]: Applicative] =
      new GameServiceCodec[F, WordleSettingsDto, String, GuessResultWithFeedback[GuessResultDto[String], FeedbackDto[List[String]]], WordleSettings, Guess, GuessResultWithFeedback[GuessResult[Guess], List[String]]] {
        def encodeSettings(settings: WordleSettings): F[WordleSettingsDto] =
          WordleSettingsDto.fromDomain(settings).pure[F]

        def makeGamePlayCodec(
          srcSettings: WordleSettingsDto,
          dstSettings: WordleSettings
        ): F[GamePlayCodec[F, String, GuessResultWithFeedback[GuessResultDto[String], FeedbackDto[List[String]]], Guess, GuessResultWithFeedback[GuessResult[Guess], List[String]]]] =
          new GamePlayCodec[F, String, GuessResultWithFeedback[GuessResultDto[String], FeedbackDto[List[String]]], Guess, GuessResultWithFeedback[GuessResult[Guess], List[String]]] {
            def encodeGuess(guess: Guess): F[String] =
              guess.value.pure[F]

            // TODO На клиенте валидация не нужна никакая вообще. Нигде, ни в каких местах. Тут мы принимаем ответ от сервера
            def decodeResult(resultDto: GuessResultWithFeedback[GuessResultDto[String], FeedbackDto[List[String]]]): F[GuessResultWithFeedback[GuessResult[Guess], List[String]]] = {
              val result: GuessResult[Guess] =
                resultDto.guessResult.result match {
                  case GuessResultStatusDto.AttemptsAvailable => GuessResult.AttemptsAvailable
                  case GuessResultStatusDto.Won => GuessResult.GameFinished(GameResult.Won)
                  case GuessResultStatusDto.Lost => GuessResult.GameFinished(GameResult.Lost(Guess.unsafeOf(resultDto.guessResult.secret.get)))
                }
              val feedback =
                resultDto.feedback.feedback

              GuessResultWithFeedback(result, feedback).pure[F]
            }
          }
            .pure[F]
      }
  }

//  def make[F[_]] =
//    new GameService[F, WordleSettings, String, ]()
}

// Решить, как проводить валидацию. Раньше у меня доменный сервис переводил данные в DTO. А теперь не понятно что.
// Т.е. путь был такой Консоль -> Валидация -> Доменный сервис -> DTO -> Server -> DTO -> Domain -> Ответ -> Dto -> клиент -> Domain
// А теперь я хочу принять ответ с консоли в терминологии DTO, и локально в GameService его провалидировать. По сути
// Я осуществляю смещение валидации в сервис. Возможно есть смысл остановиться, и сделать это сначала для NumberGame
