package game.common.distributed.codecs

import game.common.distributed.codecs.circe.FeedbackDto

trait ValidatedEncoder[F[_], P, ST, DT] {
  def encode(validationParams: P, sourceType: ST): F[Either[String, DT]]
}

trait UnsafeEncoder[ST, DT] {
  def encode(sourceType: ST): DT
}

object ResultEncoders {
  implicit def toDomainFeedbackEncoder[FBT, FB](implicit
    toDomainFBEncoder: UnsafeEncoder[FBT, FB]
  ): UnsafeEncoder[FeedbackDto[FBT], FB] =
    dto => toDomainFBEncoder.encode(dto.feedback)

  implicit def toDtoFeedbackEncoder[FB, FBT](implicit
    toDtoFBEncoder: UnsafeEncoder[FB, FBT]
  ): UnsafeEncoder[FB, FeedbackDto[FBT]] =
    domain => FeedbackDto(toDtoFBEncoder.encode(domain))

  import engine.core.domain.result.{GameResult, GuessResult}
  import game.common.distributed.codecs.circe.{GuessResultDto, GuessResultStatusDto}

  implicit def guessResultToDomainEncoder[GT, G](implicit
    toDomainGEncoder: UnsafeEncoder[GT, G]
  ): UnsafeEncoder[GuessResultDto[GT], GuessResult[G]] = dto =>
    dto.result match {
      case GuessResultStatusDto.AttemptsAvailable => GuessResult.AttemptsAvailable
      case GuessResultStatusDto.Won               => GuessResult.GameFinished(GameResult.Won)
      // Will fail with exception if server responds improperly because of empty Option: dto.secret.get
      case GuessResultStatusDto.Lost =>
        GuessResult.GameFinished(GameResult.Lost(toDomainGEncoder.encode(dto.secret.get)))
    }

  implicit def guessResultToDtoEncoder[G, GT](implicit
    toDtoGEncoder: UnsafeEncoder[G, GT]
  ): UnsafeEncoder[GuessResult[G], GuessResultDto[GT]] = {
    case GuessResult.AttemptsAvailable        => GuessResultDto(GuessResultStatusDto.AttemptsAvailable, None)
    case GuessResult.GameFinished(gameResult) => gameResult match {
      case GameResult.Won          => GuessResultDto(GuessResultStatusDto.Won, None)
      case GameResult.Lost(secret) => GuessResultDto(GuessResultStatusDto.Lost, Option(toDtoGEncoder.encode(secret)))
    }
  }

  import engine.feedback.domain.result.GuessResultWithFeedback

  // This function takes 2 any guess result (feedback) codecs and combines them into product
  // The order of combination does not matter
  implicit def guessResultToDomainEncoderWithFeedback[RT, R, FBT, FB](implicit
    rCodec: UnsafeEncoder[RT, R],
    fbCodec: UnsafeEncoder[FBT, FB]
  ): UnsafeEncoder[GuessResultWithFeedback[RT, FBT], GuessResultWithFeedback[R, FB]] = dto => {
    val guessResult = rCodec.encode(dto.guessResult)
    val feedback = fbCodec.encode(dto.feedback)
    GuessResultWithFeedback(guessResult, feedback)
  }
}