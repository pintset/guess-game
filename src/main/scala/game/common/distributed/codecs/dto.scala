package game.common.distributed.codecs

import game.common.distributed.codecs.circe.FeedbackDto

// T – Transfer Object
// D – Domain Object

trait SettingsCodec[D, T] {
  def toDomain(dto: T): Either[String, D]
  def toDto(domain: D): T
}

trait GuessCodec[S, D, T] {
  def toDomainUnsafe(dto: T): D
  def toDomain(settings: S, dto: T): Either[String, D]
  def toDto(domain: D): T
}

trait ResultCodec[D, T] {
  def toDomainUnsafe(dto: T): D
  def toDto(domain: D): T
}

trait LowPriorityResultCodecs {
//  implicit def optionFeedbackResultCodec[S, FB, FBT](implicit fbCodec: ResultCodec[S, FB, FBT]) = new ResultCodec[S, Option[FB], FeedbackDto[Option[FBT]]] {
//    def toDomain(settings: S, dto: FeedbackDto[Option[FBT]]): Either[String, Option[FB]] =
//      dto.feedback.traverse(dto => fbCodec.toDomain(settings, dto))
//
//    def toDto(domainOpt: Option[FB]): FeedbackDto[Option[FBT]] =
//      FeedbackDto(domainOpt.map(fbCodec.toDto))
//  }

  // --

//  implicit def feedbackResultCodec[S, FB, FBT](implicit fbCodec: ResultCodec[S, FB, FBT]) = new ResultCodec[S, FB, FeedbackDto[FBT]] {
//    def toDomain(settings: S, dto: FeedbackDto[FBT]): Either[String, FB] =
//      fbCodec.toDomain(settings, dto.feedback)
//
//    def toDto(domain: FB): FeedbackDto[FBT] =
//      FeedbackDto(fbCodec.toDto(domain))
//  }

  implicit def feedbackResultCodec[FB, FBT](implicit fbCodec: ResultCodec[FB, FBT]) = new ResultCodec[FB, FeedbackDto[FBT]] {
    def toDomainUnsafe(dto: FeedbackDto[FBT]): FB =
      fbCodec.toDomainUnsafe(dto.feedback)

    def toDto(domain: FB): FeedbackDto[FBT] =
      FeedbackDto(fbCodec.toDto(domain))
  }

  // --

  // Тут разница в том, что нет входного имплисита. Параметр не нужен. А выше — нужен.
//  implicit def feedbackResultCodec[S, FB] = new ResultCodec[S, FB, FeedbackDto[FB]] {
//    def toDomain(settings: S, dto: FeedbackDto[FB]): Either[String, FB] =
//      Right(dto.feedback)
//
//    def toDto(domain: FB): FeedbackDto[FB] =
//      FeedbackDto(domain)
//  }
}

trait MidPriorityResultCodecs extends LowPriorityResultCodecs {
  import engine.core.domain.result.{GameResult, GuessResult}
  import game.common.distributed.codecs.circe.{GuessResultDto, GuessResultStatusDto}

  // S бы тут на входе не нужен был, если бы не GuessCodec. А в нём проблема в том, что он на все три функции требует S, а использует только в одной функции
  // Что плохо
  implicit def guessResultCodec[S, G, GT](implicit gCodec: GuessCodec[S, G, GT]) = new ResultCodec[GuessResult[G], GuessResultDto[GT]] {
    def toDomainUnsafe(dto: GuessResultDto[GT]): GuessResult[G] =
      dto.result match {
        case GuessResultStatusDto.AttemptsAvailable => GuessResult.AttemptsAvailable
        case GuessResultStatusDto.Won => GuessResult.GameFinished(GameResult.Won)
        // Will fail with exception if server responds improperly due missing Option: dto.secret.get
        case GuessResultStatusDto.Lost => GuessResult.GameFinished(GameResult.Lost(gCodec.toDomainUnsafe(dto.secret.get)))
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
}

object ResultCodecs extends MidPriorityResultCodecs {
  import engine.feedback.domain.result.GuessResultWithFeedback

  //

//  implicit def optionResultCodec[S, D, T](implicit nonOptionResultCodec: ResultCodec[S, D, T]) = new ResultCodec[S, Option[D], Option[T]] {
//    def toDomain(settings: S, dtoOpt: Option[T]): Either[String, Option[D]] =
//      dtoOpt.traverse(dto => nonOptionResultCodec.toDomain(settings, dto))
//
//    def toDto(domainOpt: Option[D]): Option[T] =
//      domainOpt.map(nonOptionResultCodec.toDto)
//  }

  //

  //
//  implicit def guessResultCodecWithFeedback[S, G, GT, FB](implicit rCodec: ResultCodec[S, GuessResult[G], GuessResultDto[GT]], fbCodec: ResultCodec[S, FB, FeedbackDto[FB]]): ResultCodec[S, GuessResultWithFeedback[GuessResult[G], FB], GuessResultWithFeedback[GuessResultDto[GT], FeedbackDto[FB]]] = new ResultCodec[S, GuessResultWithFeedback[GuessResult[G], FB], GuessResultWithFeedback[GuessResultDto[GT], FeedbackDto[FB]]] {
//    def toDomain(settings: S, dto: GuessResultWithFeedback[GuessResultDto[GT], FeedbackDto[FB]]): Either[String, GuessResultWithFeedback[GuessResult[G], FB]] =
//      for {
//        guessResult <- rCodec.toDomain(settings, dto.guessResult)
//        feedback <- fbCodec.toDomain(settings, dto.feedback)
//      } yield GuessResultWithFeedback(guessResult, feedback)
//
//    def toDto(domain: GuessResultWithFeedback[GuessResult[G], FB]): GuessResultWithFeedback[GuessResultDto[GT], FeedbackDto[FB]] =
//      GuessResultWithFeedback(
//        rCodec.toDto(domain.guessResult),
//        fbCodec.toDto(domain.feedback)
//      )
//  }

  // This function takes 2 any result codecs and combines them into product
  // The order of combination does not matter
  implicit def guessResultCodecWithFeedback[R, RT, FB, FBT](implicit rCodec: ResultCodec[R, RT], fbCodec: ResultCodec[FB, FBT]): ResultCodec[GuessResultWithFeedback[R, FB], GuessResultWithFeedback[RT, FBT]] = new ResultCodec[GuessResultWithFeedback[R, FB], GuessResultWithFeedback[RT, FBT]] {
    def toDomainUnsafe(dto: GuessResultWithFeedback[RT, FBT]): GuessResultWithFeedback[R, FB] = {
      val guessResult = rCodec.toDomainUnsafe(dto.guessResult)
      val feedback = fbCodec.toDomainUnsafe(dto.feedback)
      GuessResultWithFeedback(guessResult, feedback)
    }

    def toDto(domain: GuessResultWithFeedback[R, FB]): GuessResultWithFeedback[RT, FBT] =
      GuessResultWithFeedback(
        rCodec.toDto(domain.guessResult),
        fbCodec.toDto(domain.feedback)
      )
  }

//  implicit def guessResultCodecWithFeedback[S, G, GT, FB, FBT](implicit rCodec: ResultCodec[S, GuessResult[G], GuessResultDto[GT]], fbCodec: ResultCodec[S, FB, FBT]) = new ResultCodec[S, GuessResultWithFeedback[GuessResult[G], FB], GuessResultWithFeedback[GuessResultDto[GT], FBT]] {
//    def toDomain(settings: S, dto: GuessResultWithFeedback[GuessResultDto[GT], FBT]): Either[String, GuessResultWithFeedback[GuessResult[G], FB]] =
//      for {
//        guessResult <- rCodec.toDomain(settings, dto.guessResult)
//        feedback <- fbCodec.toDomain(settings, dto.feedback)
//      } yield GuessResultWithFeedback(guessResult, feedback)
//
//    def toDto(domain: GuessResultWithFeedback[GuessResult[G], FB]): GuessResultWithFeedback[GuessResultDto[GT], FBT] =
//      GuessResultWithFeedback(
//        rCodec.toDto(domain.guessResult),
//        fbCodec.toDto(domain.feedback)
//      )
//  }
}