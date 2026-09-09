package game.number.distributed

import cats.Monad
import cats.implicits.{toFlatMapOps, toFunctorOps}
import engine.service.core.{GamePlay, GameService}

// T – Transfer Object
// D – Domain Object
trait SettingsCodec[D, T] {
  def toDomain(dto: T): Either[String, D]
  def toDto(domain: D): T
}

trait GuessCodec[S, D, T] {
  def toDomain(settings: S, dto: T): Either[String, D]
  def toDto(domain: D): T
}

trait ResultCodec[S, D, T] {
  def toDomain(settings: S, dto: T): Either[String, D]
  def toDto(domain: D): T
}

object ResultCodec {
  import engine.core.domain.{GameResult, GuessResult}
  import engine.feedback.domain.GuessResultWithFeedback
  import codecs.{GuessResultDto, GuessResultStatusDto}

  implicit def guessResultCodec[S, G, GT](implicit gCodec: GuessCodec[S, G, GT]) = new ResultCodec[S, GuessResult[G], GuessResultDto[GT]] {
    def toDomain(settings: S, dto: GuessResultDto[GT]): Either[String, GuessResult[G]] =
      dto.result match {
        case GuessResultStatusDto.AttemptsAvailable => Right(GuessResult.AttemptsAvailable)
        case GuessResultStatusDto.Won => Right(GuessResult.GameFinished(GameResult.Won))
        case GuessResultStatusDto.Lost =>
          dto.secret match {
            case Some(secret) =>
              gCodec.toDomain(settings, secret)
                .map(secret => GuessResult.GameFinished(GameResult.Lost(secret)))
            case None => Left(s"Failed to parse secret.")
          }
      }

    def toDto(domain: GuessResult[G]): GuessResultDto[GT] =
      domain match {
        case GuessResult.AttemptsAvailable => GuessResultDto(GuessResultStatusDto.AttemptsAvailable, None)
        case GuessResult.GameFinished(gameResult) =>
          gameResult match {
            case GameResult.Won => GuessResultDto(GuessResultStatusDto.Won, None)
            case GameResult.Lost(secret) => GuessResultDto(GuessResultStatusDto.Lost, Option(gCodec.toDto(secret)))
          }
      }
  }

  implicit def guessResultCodecWithFeedback[S, G, GT, FB](implicit rCodec: ResultCodec[S, GuessResult[G], GuessResultDto[GT]]): ResultCodec[S, GuessResultWithFeedback[GuessResult[G], FB], GuessResultWithFeedback[GuessResultDto[GT], FB]] = new ResultCodec[S, GuessResultWithFeedback[GuessResult[G], FB], GuessResultWithFeedback[GuessResultDto[GT], FB]] {
    def toDomain(settings: S, dto: GuessResultWithFeedback[GuessResultDto[GT], FB]): Either[String, GuessResultWithFeedback[GuessResult[G], FB]] =
      rCodec.toDomain(settings, dto.guessResult).map { guessResult =>
        GuessResultWithFeedback(guessResult, dto.feedback)
      }

    def toDto(domain: GuessResultWithFeedback[GuessResult[G], FB]): GuessResultWithFeedback[GuessResultDto[GT], FB] =
      GuessResultWithFeedback(
        rCodec.toDto(domain.guessResult),
        domain.feedback
      )
  }
}