package game.number.distributed

import cats.implicits.{catsSyntaxFoldOps, toBifunctorOps, toFunctorOps}
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core.GameStatus
import game.number.distributed.domain.GameId
import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
import io.circe.{Codec, Decoder, Encoder, Json, JsonObject}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
// import io.circe.generic.auto._
import io.circe.generic.semiauto.deriveCodec

object common {
  def decodeLeaf[A](target: A): Decoder[A] = {
    val expectedName = target.getClass.getSimpleName.stripSuffix("$")

    Decoder.decodeString.emap { s =>
      if (s.equalsIgnoreCase(expectedName)) Right(target)
      else Left(s"Expected status '$expectedName', but got '$s'")
    }
  }

  def encodeLeaf[A](a: A): Json =
    Json.fromString(a.getClass.getSimpleName.stripSuffix("$"))
}

// Generic
object codecs {
  import common._

  // GuessResult in Domain
  sealed trait GuessResultStatusDto

  object GuessResultStatusDto {
    case object AttemptsAvailable extends GuessResultStatusDto
    case object Won extends GuessResultStatusDto
    case object Lost extends GuessResultStatusDto

    implicit val guessResultStatusDtoDecoder: Decoder[GuessResultStatusDto] =
      decodeLeaf(GuessResultStatusDto.AttemptsAvailable).widen[GuessResultStatusDto] or
        decodeLeaf(GuessResultStatusDto.Won).widen or
        decodeLeaf(GuessResultStatusDto.Lost).widen

    implicit val guessResultStatusDtoEncoder: Encoder[GuessResultStatusDto] =
      Encoder.instance(encodeLeaf)
  }

  //

  // TODO Можно ли убрать Option в Secret? Нужно найти возможность. Ведь в случае Worlde там будет просто G
  final case class GuessResultDto[G](result: GuessResultStatusDto, secret: Option[G])

  object GuessResultDto {
    implicit def gameStatus[G] = new GameStatus[GuessResultDto[G]] {
      def gameIsFinished(guessResult: GuessResultDto[G]): Boolean =
        guessResult.result != GuessResultStatusDto.AttemptsAvailable
    }

    implicit def guessResultDtoDecoder[G: Decoder]: Decoder[GuessResultDto[G]] = deriveDecoder[GuessResultDto[G]]
    implicit def guessResultDtoEncoder[G: Encoder]: Encoder[GuessResultDto[G]] = deriveEncoder[GuessResultDto[G]].mapJson(_.dropNullValues)
  }

  //

  implicit def resultWithFeedbackFlatDecoder[R: Decoder, FB: Decoder]: Decoder[GuessResultWithFeedback[R, FB]] =
    Decoder
      .instance { c =>
        for {
          dto <- c.as[R] // Читает result и secret прямо из корня JSON
          fb  <- c.downField("feedback").as[FB]
          // fb  <- c.as[FB]
        } yield GuessResultWithFeedback(dto, fb)
      }

  implicit def resultWithFeedbackFlatEncoder[R: Encoder, FB: Encoder]: Encoder[GuessResultWithFeedback[R, FB]] =
    Encoder
      .instance[GuessResultWithFeedback[R, FB]] { r =>
        val guessResultJson = Encoder[R].apply(r.guessResult).asObject.getOrElse(JsonObject.empty)
        val feedbackJson    = Encoder[FB].apply(r.feedback)

        Json.fromJsonObject(guessResultJson.add("feedback", feedbackJson))
      }
      .mapJson(_.dropNullValues)

  //

  // GameId (Distributed)
  implicit val gameIdCodec: Codec[GameId] = Codec.forProduct1("gameId")(GameId)(_.uuid)
}

object game_specific_codecs {
  import common._

  final case class GuessNumberGameSettingsDto(minNumber: Int, maxNumber: Int, maxNumberOfAttempts: Int)

  implicit val settingsCodec: Codec[GuessNumberGameSettingsDto] = deriveCodec[GuessNumberGameSettingsDto]

  implicit val guessNumberGameFeedbackDecoder: Decoder[GuessNumberGameFeedback] =
    decodeLeaf(GuessNumberGameFeedback.Lower).widen or decodeLeaf(GuessNumberGameFeedback.Greater).widen

  implicit val guessNumberGameFeedbackEncoder: Encoder[GuessNumberGameFeedback] =
    Encoder.instance(encodeLeaf)
}

//object domain_codecs {
//  // TODO Убрать вот этот импорт на кодеки. Нужно сделать так, чтобы я тут не ссылался на имплиситы вообще. Мне
//  // здесь нужны только типы (GuessResultDto) Из-за таких ссылок есть проблемы с компиляцией
//  import codecs.{GuessResultDto, GuessResultStatusDto}
//
//  implicit def guessResultCodec[S, G, GT](implicit gCodec: GuessCodec[S, G, GT]) = new ResultCodec[S, GuessResult[G], GuessResultDto[GT]] {
//    def toDomain(settings: S, dto: GuessResultDto[GT]): Either[String, GuessResult[G]] =
//      dto.result match {
//        case GuessResultStatusDto.AttemptsAvailable => Right(GuessResult.AttemptsAvailable)
//        case GuessResultStatusDto.Won => Right(GuessResult.GameFinished(GameResult.Won))
//        case GuessResultStatusDto.Lost =>
//          dto.secret match {
//            case Some(secret) =>
//              gCodec.toDomain(settings, secret)
//                .map(secret => GuessResult.GameFinished(GameResult.Lost(secret)))
//            case None => Left(s"Failed to parse secret.")
//          }
//      }
//
//    def toDto(domain: GuessResult[G]): GuessResultDto[GT] =
//      domain match {
//        case GuessResult.AttemptsAvailable => GuessResultDto(GuessResultStatusDto.AttemptsAvailable, None)
//        case GuessResult.GameFinished(gameResult) =>
//          gameResult match {
//            case GameResult.Won => GuessResultDto(GuessResultStatusDto.Won, None)
//            case GameResult.Lost(secret) => GuessResultDto(GuessResultStatusDto.Lost, Option(gCodec.toDto(secret)))
//          }
//      }
//  }
//
//  implicit def guessResultCodecWithFeedback[S, G, GT, FB](implicit rCodec: ResultCodec[S, GuessResult[G], GuessResultDto[GT]]): ResultCodec[S, GuessResultWithFeedback[GuessResult[G], FB], GuessResultWithFeedback[GuessResultDto[GT], FB]] = new ResultCodec[S, GuessResultWithFeedback[GuessResult[G], FB], GuessResultWithFeedback[GuessResultDto[GT], FB]] {
//    def toDomain(settings: S, dto: GuessResultWithFeedback[GuessResultDto[GT], FB]): Either[String, GuessResultWithFeedback[GuessResult[G], FB]] =
//      rCodec.toDomain(settings, dto.guessResult).map { guessResult =>
//        GuessResultWithFeedback(guessResult, dto.feedback)
//      }
//
//    def toDto(domain: GuessResultWithFeedback[GuessResult[G], FB]): GuessResultWithFeedback[GuessResultDto[GT], FB] =
//      GuessResultWithFeedback(
//        rCodec.toDto(domain.guessResult),
//        domain.feedback
//      )
//  }
//}

object game_specific_domain_codecs {
  // TODO Тут тоже что и выше. Оставляем ссылки на типы. Не импортируем лишнее — имплиситы
  // import game_specific_codecs._
  import game_specific_codecs.GuessNumberGameSettingsDto
  import game.number.standalone.model.domain.Guess

  implicit val settingsCodec = new SettingsCodec[GuessNumberGameSettings, GuessNumberGameSettingsDto] {
    def toDomain(dto: GuessNumberGameSettingsDto): Either[String, GuessNumberGameSettings] =
      GuessNumberGameSettings.make(dto.minNumber, dto.maxNumber, dto.maxNumberOfAttempts)
        .toEither
        .leftMap(_.mkString_("", "; ", ""))

    def toDto(domain: GuessNumberGameSettings): GuessNumberGameSettingsDto =
      GuessNumberGameSettingsDto(domain.minNumber.value, domain.maxNumber.value, domain.maxNumberOfAttempts)
  }

  // TODO Сделать Guess[A]?
  implicit val guessCodec = new GuessCodec[GuessNumberGameSettings, Guess, Int] {
    def toDomain(settings: GuessNumberGameSettings, dto: Int): Either[String, Guess] =
      Guess.make(settings, dto)

    def toDto(domain: Guess): Int =
      domain.value
  }
}
