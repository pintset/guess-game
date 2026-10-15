package game.common.distributed.codecs

import game.common.distributed.codecs.circe.FeedbackDto

// T – Transfer Object
// D – Domain Object
//trait ToDomainEncoder[P, D, T] {
//  def toDomain(validationParams: P, dto: T): Either[String, D]
//}
//
//trait ToDomainUnsafeEncoder[D, T] {
//  def toDomainUnsafe(dto: T): D
//}
//
//trait ToDtoEncoder[D, T] {
//  def toDto(domain: D): T
//}

//

trait ValidatedEncoder[F[_], P, ST, DT] {
  def encode(validationParams: P, sourceType: ST): F[Either[String, DT]]
}

//trait ValidatedEncoder[F[_], P, ST, DT] {
//  def encode(validationParams: F[P], sourceType: ST): F[Either[String, DT]]
//}

trait UnsafeEncoder[ST, DT] {
  def encode(sourceType: ST): DT
}

//


//trait SettingsCodec[D, T] {
//  def toDomain(dto: T): Either[String, D]
//  def toDto(domain: D): T
//}
//
//trait UnsafeCodec[S, D, T] {
//  def toDomain(settings: S, dto: T): Either[String, D]
//  def toDto(domain: D): T
//}
//
//trait SafeCodec[D, T] {
//  def toDomain(dto: T): Either[String, D]
//  def toDto(domain: D): T
//}
//
//trait GuessCodec[S, D, T] {
//  def toDomainUnsafe(dto: T): D
//  def toDomain(settings: S, dto: T): Either[String, D]
//  def toDto(domain: D): T
//}
//
//trait ResultCodec[D, T] {
//  def toDomainUnsafe(dto: T): D
//  def toDto(domain: D): T
//}

//trait SettingsCodec[D, T] extends ToDomainEncoder[Any, D, T] with ToDtoEncoder[D, T]
//
//trait SafeGuessCodec[S, D, T] extends ToDomainEncoder[S, D, T] with ToDomainUnsafeEncoder[D, T] with ToDtoEncoder[D, T]
//trait GuessCodec[D, T] extends ToDomainUnsafeEncoder[D, T] with ToDtoEncoder[D, T]
//
//trait ResultCodec[D, T] extends ToDomainUnsafeEncoder[D, T] with ToDtoEncoder[D, T]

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

  // Both unsafe
  // FB => FeedbackDto[FBT]
  // FeedbackDto[FBT] => FB

  implicit def toDomainFeedbackEncoder[FBT, FB](implicit toDomainFBEncoder: UnsafeEncoder[FBT, FB]) = new UnsafeEncoder[FeedbackDto[FBT], FB] {
    def encode(dto: FeedbackDto[FBT]): FB =
      toDomainFBEncoder.encode(dto.feedback)
  }

  implicit def toDtoFeedbackEncoder[FB, FBT](implicit toDtoFBEncoder: UnsafeEncoder[FB, FBT]) = new UnsafeEncoder[FB, FeedbackDto[FBT]] {
    def encode(domain: FB): FeedbackDto[FBT] =
      FeedbackDto(toDtoFBEncoder.encode(domain))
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
  implicit def guessResultToDomainEncoder[GT, G](implicit toDomainGEncoder: UnsafeEncoder[GT, G]) = new UnsafeEncoder[GuessResultDto[GT], GuessResult[G]] {
    def encode(dto: GuessResultDto[GT]): GuessResult[G] =
      dto.result match {
        case GuessResultStatusDto.AttemptsAvailable => GuessResult.AttemptsAvailable
        case GuessResultStatusDto.Won => GuessResult.GameFinished(GameResult.Won)
        // Will fail with exception if server responds improperly due missing Option: dto.secret.get
        case GuessResultStatusDto.Lost => GuessResult.GameFinished(GameResult.Lost(toDomainGEncoder.encode(dto.secret.get)))
      }
  }

  implicit def guessResultToDtoEncoder[G, GT](implicit toDtoGEncoder: UnsafeEncoder[G, GT]) = new UnsafeEncoder[GuessResult[G], GuessResultDto[GT]] {
    def encode(domain: GuessResult[G]): GuessResultDto[GT] =
      domain match {
        case GuessResult.AttemptsAvailable => GuessResultDto(GuessResultStatusDto.AttemptsAvailable, None)
        case GuessResult.GameFinished(gameResult) =>
          gameResult match {
            case GameResult.Won => GuessResultDto(GuessResultStatusDto.Won, None)
            case GameResult.Lost(secret) => GuessResultDto(GuessResultStatusDto.Lost, Option(toDtoGEncoder.encode(secret)))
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
  // Обе штуки ниже одинаковые
  implicit def guessResultToDomainEncoderWithFeedback[RT, R, FBT, FB](implicit rCodec: UnsafeEncoder[RT, R], fbCodec: UnsafeEncoder[FBT, FB]): UnsafeEncoder[GuessResultWithFeedback[RT, FBT], GuessResultWithFeedback[R, FB]] = new UnsafeEncoder[GuessResultWithFeedback[RT, FBT], GuessResultWithFeedback[R, FB]] {
    def encode(dto: GuessResultWithFeedback[RT, FBT]): GuessResultWithFeedback[R, FB] = {
      val guessResult = rCodec.encode(dto.guessResult)
      val feedback = fbCodec.encode(dto.feedback)
      GuessResultWithFeedback(guessResult, feedback)
    }
  }

//  implicit def guessResultToDtoEncoderWithFeedback[R, RT, FB, FBT](implicit rCodec: UnsafeEncoder[R, RT], fbCodec: UnsafeEncoder[FB, FBT]): UnsafeEncoder[GuessResultWithFeedback[R, FB], GuessResultWithFeedback[RT, FBT]] = new UnsafeEncoder[GuessResultWithFeedback[R, FB], GuessResultWithFeedback[RT, FBT]] {
//    def encode(domain: GuessResultWithFeedback[R, FB]): GuessResultWithFeedback[RT, FBT] =
//      GuessResultWithFeedback(
//        rCodec.encode(domain.guessResult),
//        fbCodec.encode(domain.feedback)
//      )
//  }

//////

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