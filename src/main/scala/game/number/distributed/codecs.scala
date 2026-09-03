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
import game.number.distributed.game_specific_codecs.domain_codecs.{GuessNumberGameSettingsDto, GuessResultDto, GuessResultStatusDto, guessCodec}
import game.number.distributed.game_specific_codecs.domain_codecs.GuessResultStatusDto.AttemptsAvailable
import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
import io.circe.syntax.EncoderOps
import io.circe.{Codec, Decoder, Encoder, Json, JsonObject}
import io.circe.generic.extras.Configuration
import io.circe.generic.extras.semiauto.{deriveConfiguredCodec, deriveConfiguredDecoder, deriveConfiguredEncoder, deriveConfiguredFor, deriveExtrasCodec}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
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
  implicit val gameIdCodec: Codec[GameId] = Codec.forProduct1("gameId")(GameId)(_.uuid)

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

  // implicit val resultDecoder: Decoder[GuessResultDto[Int, Option[GuessNumberGameFeedback]]] = deriveDecoder[NumberGameProtocolDto#Result]
  // implicit val resultDecoder: Decoder[GuessResultDto[Int]] = deriveDecoder[GuessResultDto[Int]]

//  implicit val resultDecoder: Decoder[GuessResultWithFeedback[GuessResultDto[Int], Option[GuessNumberGameFeedback]]] = deriveDecoder[NumberGameProtocolDto#Result]
//  implicit val resultEncoder: Encoder[GuessResultWithFeedback[GuessResultDto[Int], Option[GuessNumberGameFeedback]]] = deriveEncoder[NumberGameProtocolDto#Result]

//  // TODO Потенциально фидбек можно заменить на FB
//  // Убрать lazy val. Перетасовать порядок implicit так чтобы в lazy val не было необходимости
//  private lazy val rawResultCodec: Codec[GuessResultWithFeedback[GuessResultDto[Int], Option[GuessNumberGameFeedback]]] =
//    Codec
//      .forProduct3(
//        "result",
//        "feedback",
//        "secret"
//      ) { (r: GuessResultStatusDto, fb: Option[GuessNumberGameFeedback], secret: Option[Int]) =>
//        GuessResultWithFeedback(GuessResultDto(r, secret), fb)
//      } { grwf: GuessResultWithFeedback[GuessResultDto[Int], Option[GuessNumberGameFeedback]] =>
//        (grwf.guessResult.result, grwf.feedback, grwf.guessResult.secret)
//      }
//
//  implicit lazy val resultDecoder: Decoder[GuessResultWithFeedback[GuessResultDto[Int], Option[GuessNumberGameFeedback]]] = rawResultCodec
//  implicit lazy val resultEncoder: Encoder[GuessResultWithFeedback[GuessResultDto[Int], Option[GuessNumberGameFeedback]]] = rawResultCodec.mapJson(_.dropNullValues)

//  // TODO Потенциально фидбек можно заменить на FB
//  // Убрать lazy val. Перетасовать порядок implicit так чтобы в lazy val не было необходимости
//  private def rawResultCodec[G: Decoder: Encoder, FB: Decoder: Encoder]: Codec[GuessResultWithFeedback[GuessResultDto[G], FB]] =
//    Codec
//      .forProduct3(
//        "result",
//        "feedback",
//        "secret"
//      ) { (status: GuessResultStatusDto, fb: FB, secret: Option[G]) =>
//        GuessResultWithFeedback(GuessResultDto(status, secret), fb)
//      } { r =>
//        (r.guessResult.result, r.feedback, r.guessResult.secret)
//      }
//
//  implicit lazy val resultDecoder: Decoder[GuessResultWithFeedback[GuessResultDto[Int], Option[GuessNumberGameFeedback]]] = rawResultCodec[Int, Option[GuessNumberGameFeedback]]
//  implicit lazy val resultEncoder: Encoder[GuessResultWithFeedback[GuessResultDto[Int], Option[GuessNumberGameFeedback]]] = rawResultCodec[Int, Option[GuessNumberGameFeedback]].mapJson(_.dropNullValues)

  def flatDecoder[R: Decoder, FB: Decoder]: Decoder[GuessResultWithFeedback[R, FB]] =
    Decoder
      .instance { c =>
        for {
          dto <- c.as[R] // Читает result и secret прямо из корня JSON
          fb  <- c.downField("feedback").as[FB]
          // fb  <- c.as[FB]
        } yield GuessResultWithFeedback(dto, fb)
      }

  def flatEncoder[R: Encoder, FB: Encoder]: Encoder[GuessResultWithFeedback[R, FB]] =
    Encoder
      .instance[GuessResultWithFeedback[R, FB]] { r =>
        val guessResultJson = Encoder[R].apply(r.guessResult).asObject.getOrElse(JsonObject.empty)
        val feedbackJson    = Encoder[FB].apply(r.feedback)
        // val feedbackJson    = Encoder[FB].apply(r.feedback).asObject.getOrElse(JsonObject.empty)

        // Добавляем feedback к полям guessResult, сплющивая их на один уровень
        Json.fromJsonObject(guessResultJson.add("feedback", feedbackJson))
        // Json.fromJsonObject(guessResultJson.deepMerge(feedbackJson))
      }
      .mapJson(_.dropNullValues)

  implicit lazy val resultDecoder: Decoder[GuessResultWithFeedback[GuessResultDto[Int], Option[GuessNumberGameFeedback]]] = flatDecoder[GuessResultDto[Int], Option[GuessNumberGameFeedback]]
  implicit lazy val resultEncoder: Encoder[GuessResultWithFeedback[GuessResultDto[Int], Option[GuessNumberGameFeedback]]] = flatEncoder[GuessResultDto[Int], Option[GuessNumberGameFeedback]]

//  case class FeedbackDto[FB](feedback: FB)
//  implicit def feedbackDecoder[FB: Decoder: Encoder]: Codec[FeedbackDto[FB]] = deriveCodec[FeedbackDto[FB]]
//
//  implicit lazy val resultDecoder: Decoder[GuessResultWithFeedback[GuessResultDto[Int], FeedbackDto[Option[GuessNumberGameFeedback]]]] = flatDecoder[GuessResultDto[Int], FeedbackDto[Option[GuessNumberGameFeedback]]]
//  implicit lazy val resultEncoder: Encoder[GuessResultWithFeedback[GuessResultDto[Int], FeedbackDto[Option[GuessNumberGameFeedback]]]] = flatEncoder[GuessResultDto[Int], FeedbackDto[Option[GuessNumberGameFeedback]]]

  //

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

    // GuessResultWithFeedback analog. Нужен ли мне этот тип? Ради чего? Ведь кодек, я по идее, я могу собрать просто из продукта
    // GuessResultWithFeedback по идее даже возможно использовать. Там просто название филда другое + secret тут ещё.
    // secret входит в GuessResult
    // Т.е. мне нужно уметь декодировать GuessResult в 2 филда на одном уровне
    final case class GuessResultDto[G](result: GuessResultStatusDto, secret: Option[G])

    object GuessResultDto {
      implicit def gameStatus[G] = new GameStatus[GuessResultDto[G]] {
        def gameIsFinished(guessResult: GuessResultDto[G]): Boolean =
          guessResult.result != GuessResultStatusDto.AttemptsAvailable
      }

      // Dto GameStatus
//      implicit def gameStatusWithFeedbackDto[G, FB](implicit : GameStatus[GuessResultWithFeedback[GuessResultDto[G], FB]] =
//        _.guessResult.result.gameIsFinished

      // Относится к определению внизу
      implicit val customConfig: Configuration = Configuration.default
      implicit def guessResultDtoDecoder[G: Decoder]: Decoder[GuessResultDto[G]] = deriveConfiguredDecoder[GuessResultDto[G]]
      implicit def guessResultDtoEncoder[G: Encoder]: Encoder[GuessResultDto[G]] = deriveConfiguredEncoder[GuessResultDto[G]].mapJson(_.dropNullValues)
    }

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

//    implicit def feedbackCodec[S, FB]: ResultCodec[S, FB, FB] = new ResultCodec[S, FB, FB] {
//      def toDomain(settings: S, dto: FB): Either[String, FB] = Right(dto)
//      def toDto(domain: FB): FB = domain
//    }
//
//    implicit def guessResultCodecWithFeedback[S, R, RT, FB, FBT](implicit rCodec: ResultCodec[S, R, RT], fbCodec: ResultCodec[S, FB, FBT]): ResultCodec[S, GuessResultWithFeedback[R, FB], GuessResultWithFeedback[RT, FBT]] = new ResultCodec[S, GuessResultWithFeedback[R, FB], GuessResultWithFeedback[RT, FBT]] {
//      def toDomain(settings: S, dto: GuessResultWithFeedback[RT, FBT]): Either[String, GuessResultWithFeedback[R, FB]] =
//        for {
//          r <- rCodec.toDomain(settings, dto.guessResult)
//          fb <- fbCodec.toDomain(settings, dto.feedback)
//        } yield GuessResultWithFeedback(r, fb)
//
//      def toDto(domain: GuessResultWithFeedback[R, FB]): GuessResultWithFeedback[RT, FBT] =
//        GuessResultWithFeedback(
//          rCodec.toDto(domain.guessResult),
//          fbCodec.toDto(domain.feedback)
//        )
//    }
  }
}
