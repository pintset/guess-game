package game.wordle.distributed.server.services

import cats.Functor
import cats.implicits.toFunctorOps
import engine.core.domain.result.{GameResult, GuessResult}
import engine.core.services.{GamePlay, GameService}
import engine.feedback.domain.result.GuessResultWithFeedback
import game.common.distributed.codecs.circe.{FeedbackDto, GuessResultDto, GuessResultStatusDto}
import game.wordle.distributed.dto.WordleSettingsDto
import game.wordle.domain.{Guess, WordleSettings}

object WordleDtoServerGameService {
  def make[F[_]: Functor](
    gameService: GameService[F, WordleSettings, Guess, GuessResultWithFeedback[GuessResult[Guess], List[String]]]
  ): GameService[F, WordleSettingsDto, String, GuessResultWithFeedback[GuessResultDto[String], FeedbackDto[List[String]]]] =
    new GameService[F, WordleSettingsDto, String, GuessResultWithFeedback[GuessResultDto[String], FeedbackDto[List[String]]]] {
      def createGame(settingsDto: WordleSettingsDto): F[GamePlay[F, String, GuessResultWithFeedback[GuessResultDto[String], FeedbackDto[List[String]]]]] = {
        val settings = WordleSettings(settingsDto.language, settingsDto.maxNumberOfAttempts)
        gameService.createGame(settings).map { gamePlay =>
          new GamePlay[F, String, GuessResultWithFeedback[GuessResultDto[String], FeedbackDto[List[String]]]] {
            def makeGuess(guess: String): F[GuessResultWithFeedback[GuessResultDto[String], FeedbackDto[List[String]]]] =
              gamePlay.makeGuess(Guess.unsafeOf(guess)).map { result =>
                val resultDto =
                  result.guessResult match {
                    case GuessResult.AttemptsAvailable => GuessResultDto(GuessResultStatusDto.AttemptsAvailable, None)
                    case GuessResult.GameFinished(gameResult) => gameResult match {
                      case GameResult.Won => GuessResultDto(GuessResultStatusDto.Won, None)
                      case GameResult.Lost(secret) => GuessResultDto(GuessResultStatusDto.Lost, Some(secret.value))
                    }
                  }
                val fbDto = FeedbackDto(result.feedback)
                GuessResultWithFeedback(resultDto, fbDto)
              }
          }
        }
      }
    }
}