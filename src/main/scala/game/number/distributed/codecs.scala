package game.number.distributed

import cats.Foldable.ops.toAllFoldableOps
import cats.Reducible.ops.toAllReducibleOps
import cats.implicits.{catsSyntaxEitherId, catsSyntaxFoldOps, toBifunctorOps, toFoldableOps, toFunctorOps}
import cats.instances.map
import engine.core.domain.GameResult.Won
import engine.core.domain.{GameId, GameResult, GuessResult}
import engine.core.syntax.GuessResultOps
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core.GameStatus
import game.number.GuessNumberGame.Console.NumberGameProtocolDto
import game.number.distributed.game_specific_codecs.domain_codecs.{GuessNumberGameSettingsDto, GuessResultDto, GuessResultStatusDto}
import game.number.distributed.game_specific_codecs.domain_codecs.GuessResultStatusDto.AttemptsAvailable
import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
import io.circe.syntax.EncoderOps
import io.circe.{Codec, Decoder, Encoder, Json}
import io.circe.generic.extras.Configuration
import io.circe.generic.extras.semiauto.{deriveConfiguredCodec, deriveConfiguredDecoder, deriveConfiguredEncoder, deriveConfiguredFor, deriveExtrasCodec}
import io.circe.generic.semiauto.deriveDecoder
// import io.circe.generic.auto._
import io.circe.generic.semiauto.deriveCodec

import java.util.UUID

object common {
  // Хелпер для декодирования чистой строки в case object
//  def decodeLeaf[A](target: A): Decoder[A] =
//    Decoder.decodeString.emap { s =>
//      if (s.toLowerCase == target.getClass.getSimpleName.stripSuffix("$").toLowerCase) Right(target)
//      else Left(s"Expected string '${s}', but got different value")
//    }

  def decodeLeaf[A](target: A): Decoder[A] = {
    val expectedName = target.getClass.getSimpleName.stripSuffix("$")

    Decoder.decodeString.emap { s =>
      if (s.equalsIgnoreCase(expectedName))
        Right(target)
      else
        Left(s"Expected status '$expectedName', but got '$s'")
    }
  }

  def encodeLeaf[A](a: A): Json =
    // Json.fromString(a.getClass.getSimpleName.stripSuffix("$").toLowerCase)
    Json.fromString(a.getClass.getSimpleName.stripSuffix("$"))
}

// Generic
object codecs {
  import common._

  // GameId
  implicit val gameIdEncoder: Encoder[GameId] = Encoder[UUID].contramap[GameId](_.uuid)
  implicit val gameIdDecoder: Decoder[GameId] = Decoder[UUID].map(GameId)

//  implicit val customConfig: Configuration = Configuration.default
//    .withDiscriminator("type")
//    .withPascalCaseConstructorNames
//
//  implicit def guessResultCodec[A: Encoder]: Encoder[GuessResult[A]] = deriveConfiguredEncoder[GuessResult[A]]

  //

//  implicit val customConfig: Configuration = Configuration.default
//  implicit def gameResultCodec[A: Codec]: Codec[GameResult[A]] = deriveConfiguredCodec[GameResult[A]]


  // Works
  /////
//  implicit def decodeOutcome[A: Decoder]: Decoder[GuessResult[A]] =
//    decodeLeaf(GuessResult.AttemptsAvailable).widen or Decoder[GuessResult.GameFinished[A]].widen

//  implicit def encodeOutcome[A: Encoder]: Encoder[GuessResult[A]] = Encoder.instance {
//    case GuessResult.AttemptsAvailable => encodeLeaf(GuessResult.AttemptsAvailable)
//    case res: GuessResult.GameFinished[A] => res.asJson
//  }
  /////

  ///

  // Game Result (Not bad variant for GameResult
//  implicit def decodeGameResult[A: Decoder]: Decoder[GameResult[A]] =
//    decodeLeaf(GameResult.Won).widen or Decoder[GameResult.Lost[A]].widen

//  implicit def encodeGameResult[A: Encoder]: Encoder[GameResult[A]] = Encoder.instance {
//    case GameResult.Won => encodeLeaf(GameResult.Won)
//    case res: GameResult.Lost[A] => res.asJson
//  }

//  implicit def encodeGameResult[A: Encoder]: Encoder[GameResult[A]] = Encoder.instance {
//    case GameResult.Won => encodeLeaf(GameResult.Won)
//    case res: GameResult.Lost[A] => res.asJson
//  }

  ///

//  implicit def decodeGuessResult[A: Decoder]: Decoder[GuessResult[A]] =
//    decodeLeaf(GuessResult.AttemptsAvailable).widen or Decoder[GameResult[A]].map(GuessResult.GameFinished).widen
//
//  implicit def encodeGuessResult[A: Encoder]: Encoder[GuessResult[A]] = Encoder.instance {
//    case GuessResult.AttemptsAvailable => encodeLeaf(GuessResult.AttemptsAvailable)
//    case GuessResult.GameFinished(gameResult) => gameResult.asJson
//  }

  // Убрать option у feedback. Если None – не выводить ничего
}

object game_specific_codecs {
  import common._

  // import game.number.standalone.model.domain
  import game.number.standalone.model.domain.Guess

  // Guess
  // implicit val guessDecoder: Decoder[Guess] = Decoder[Int].emap(Guess.make)
//  implicit val guessDecoder: Decoder[Guess] = Decoder[Int].map(Guess.unsafeOf)

  // TODO Есть проблема с типом в результате. Там сидит полновесный Guess, а хотелось бы Int
  // Не ясно как это потом декодировать
  // implicit val guessEncoder: Encoder[Guess] = Encoder[Int].contramap[Guess](_.value)
//


  // Старая реализация
//  private def objectName(o: Any): String =
//    o.getClass.getSimpleName.stripSuffix("$").toLowerCase // или toCamelCase при необходимости
//
//  implicit val guessNumberGameFeedbackEncoder: Encoder[GuessNumberGameFeedback] =
//    Encoder.encodeString.contramap(objectName)
//
//  implicit val guessNumberGameFeedbackDecoder: Decoder[GuessNumberGameFeedback] =
//    Decoder.decodeString.emap {
//      case s if s == objectName(GuessNumberGameFeedback.Lower)   => Right(GuessNumberGameFeedback.Lower)
//      case s if s == objectName(GuessNumberGameFeedback.Greater) => Right(GuessNumberGameFeedback.Greater)
//      case other => Left(s"Unsupported feedback value: $other")
//    }

  implicit val resultDecoder: Decoder[GuessResultDto[Int, Option[GuessNumberGameFeedback]]] = deriveDecoder[NumberGameProtocolDto#Result]

  implicit val settingsCodec: Codec[GuessNumberGameSettingsDto] = deriveCodec[GuessNumberGameSettingsDto]

  implicit val guessNumberGameFeedbackDecoder: Decoder[GuessNumberGameFeedback] =
    decodeLeaf(GuessNumberGameFeedback.Lower).widen or decodeLeaf(GuessNumberGameFeedback.Greater).widen

  implicit val guessNumberGameFeedbackEncoder: Encoder[GuessNumberGameFeedback] =
    Encoder.instance(encodeLeaf)

//  implicit val optionGuessNumberGameFeedbackDecoder: Decoder[Option[GuessNumberGameFeedback]] = Decoder.decodeOption[GuessNumberGameFeedback]
//  implicit val optionGuessNumberGameFeedbackEncoder: Encoder[Option[GuessNumberGameFeedback]] = Encoder.encodeOption[GuessNumberGameFeedback]

//  implicit def optionDecoder[T: Decoder]: Decoder[Option[T]] =
//    Decoder.decodeOption[T]

//  final case class GuessNumberGameSettingsDto(minNumber: Int, maxNumber: Int, maxNumberOfAttempts: Int)
//
//  implicit val guessNumberSettingsDecoder = Decoder[GuessNumberGameSettingsDto].emap { dto =>
//    GuessNumberGameSettings.make(dto.minNumber, dto.maxNumber, dto.maxNumberOfAttempts)
//      .toEither
//      .leftMap(_.mkString_("", "; ", ""))
//  }
//
//  // TODO По идее, оно должно работать просто из Guess декодера. Проверить потом
//  implicit val guessNumberSettingsEncoder = Decoder[GuessNumberGameSettings].map { s =>
//    GuessNumberGameSettingsDto(s.minNumber.value, s.maxNumber.value, s.maxNumberOfAttempts)
//  }

  // implicit val guessNumberGameFeedbackEncoder: Encoder[GuessNumberGameFeedback] = deriveConfiguredEncoder[GuessNumberGameFeedback]

  object domain_codecs {
    final case class GuessNumberGameSettingsDto(minNumber: Int, maxNumber: Int, maxNumberOfAttempts: Int)

    implicit val settingsCodec = new SettingsCodec[GuessNumberGameSettings, GuessNumberGameSettingsDto] {
      def toDomain(dto: GuessNumberGameSettingsDto): Either[String, GuessNumberGameSettings] =
        GuessNumberGameSettings.make(dto.minNumber, dto.maxNumber, dto.maxNumberOfAttempts)
          .toEither
          .leftMap(_.mkString_("", "; ", ""))

      def toDto(domain: GuessNumberGameSettings): GuessNumberGameSettingsDto =
        GuessNumberGameSettingsDto(domain.minNumber.value, domain.maxNumber.value, domain.maxNumberOfAttempts)
    }

    implicit val guessCodec = new GuessCodec[GuessNumberGameSettings, Guess, Int] {
      def toDomain(settings: GuessNumberGameSettings, dto: Int): Either[String, Guess] =
        Guess.make(settings, dto)

      def toDto(domain: Guess): Int =
        domain.value
    }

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

    final case class GuessResultDto[G, FB](result: GuessResultStatusDto, feedback: FB, secret: Option[G])
    object GuessResultDto {
      implicit def gameStatus[G, FB] = new GameStatus[GuessResultDto[G, FB]] {
        def gameIsFinished(guessResult: GuessResultDto[G, FB]): Boolean =
          guessResult.result != GuessResultStatusDto.AttemptsAvailable
      }

      // Относится к определению внизу
      implicit val customConfig: Configuration = Configuration.default
      implicit def guessResultDtoDecoder[G: Decoder, FB: Decoder]: Decoder[GuessResultDto[G, FB]] = deriveConfiguredDecoder[GuessResultDto[G, FB]]
      implicit def guessResultDtoEncoder[G: Encoder, FB: Encoder]: Encoder[GuessResultDto[G, FB]] = deriveConfiguredEncoder[GuessResultDto[G, FB]].mapJson(_.dropNullValues)

//      implicit def guessResultDtoCodec[G, FB]: Encoder[GuessResultDto[G, FB]] = Encoder.instance { dto =>
//        Json.obj(
//          "guessResult"  -> dto.guessResult.asJson,
//          "guessFeedback" -> dto.guessFeedback.asJson,
//          "gameSecret"   -> dto.gameSecret.asJson
//        ).dropNullValues
//      }
    }

    implicit def guessResultCodec[S, G, GT, FB](implicit gCodec: GuessCodec[S, G, GT]) = new ResultCodec[S, GuessResultWithFeedback[GuessResult[G], FB], GuessResultDto[GT, FB]] {
      def toDomain(settings: S, dto: GuessResultDto[GT, FB]): Either[String, GuessResultWithFeedback[GuessResult[G], FB]] = {
        val guessResult: Either[String, GuessResult[G]] =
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

        guessResult.map(r => GuessResultWithFeedback(r, dto.feedback))
      }

      def toDto(domain: GuessResultWithFeedback[GuessResult[G], FB]): GuessResultDto[GT, FB] =
        domain.guessResult match {
          case GuessResult.AttemptsAvailable => GuessResultDto(GuessResultStatusDto.AttemptsAvailable, domain.feedback, None)
          case GuessResult.GameFinished(gameResult) =>
            gameResult match {
              case GameResult.Won => GuessResultDto(GuessResultStatusDto.Won, domain.feedback, None)
              case GameResult.Lost(secret) => GuessResultDto(GuessResultStatusDto.Lost, domain.feedback, Option(gCodec.toDto(secret)))
            }
        }
    }
  }
}
