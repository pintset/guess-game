package game.number.distributed

import cats.implicits.toFunctorOps
import engine.core.domain.{GameId, GameResult, GuessResult}
import game.number.standalone.model.domain.GuessNumberGameFeedback
import io.circe.syntax.EncoderOps
import io.circe.{Codec, Decoder, Encoder, Json}
import io.circe.generic.extras.Configuration
import io.circe.generic.extras.semiauto.{deriveConfiguredCodec, deriveConfiguredEncoder}
import io.circe.generic.auto._

import java.util.UUID

// Generic
object codecs {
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

  //

  // Хелпер для декодирования чистой строки в case object
  private def decodeLeaf[A](target: A): Decoder[A] =
    Decoder.decodeString.emap { s =>
      if (s == target.getClass.getSimpleName.stripSuffix("$").toLowerCase) Right(target)
      else Left(s"Expected string '${s}', but got different value")
    }

  // Хелпер для кодирования case object в виде чистой строки
  // Тут аналогия с objectName в game_specific_codecs
  private def encodeLeaf[A](a: A): Json =
    Json.fromString(a.getClass.getSimpleName.stripSuffix("$").toLowerCase)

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
  implicit def decodeGameResult[A: Decoder]: Decoder[GameResult[A]] =
    decodeLeaf(GameResult.Won).widen or Decoder[GameResult.Lost[A]].widen

//  implicit def encodeGameResult[A: Encoder]: Encoder[GameResult[A]] = Encoder.instance {
//    case GameResult.Won => encodeLeaf(GameResult.Won)
//    case res: GameResult.Lost[A] => res.asJson
//  }

  implicit def encodeGameResult[A: Encoder]: Encoder[GameResult[A]] = Encoder.instance {
    case GameResult.Won => encodeLeaf(GameResult.Won)
    case res: GameResult.Lost[A] => res.asJson
  }

  ///

  implicit def decodeGuessResult[A: Decoder]: Decoder[GuessResult[A]] =
    decodeLeaf(GuessResult.AttemptsAvailable).widen or Decoder[GameResult[A]].map(GuessResult.GameFinished).widen

  implicit def encodeGuessResult[A: Encoder]: Encoder[GuessResult[A]] = Encoder.instance {
    case GuessResult.AttemptsAvailable => encodeLeaf(GuessResult.AttemptsAvailable)
    case GuessResult.GameFinished(gameResult) => gameResult.asJson
  }
}

object game_specific_codecs {
  import game.number.standalone.model.domain
  import game.number.standalone.model.domain.Guess

  // Guess
  implicit val guessEncoder: Encoder[Guess] = Encoder[Int].contramap[Guess](_.value)
  // TODO Validation is required. Via request any Int value can be freely passed
  implicit val guessDecoder: Decoder[Guess] = Decoder[Int].map(Guess.unsafeOf)

  private def objectName(o: Any): String =
    o.getClass.getSimpleName.stripSuffix("$").toLowerCase // или toCamelCase при необходимости

  implicit val guessNumberGameFeedbackEncoder: Encoder[GuessNumberGameFeedback] =
    Encoder.encodeString.contramap(objectName)

  implicit val guessNumberGameFeedbackDecoder: Decoder[GuessNumberGameFeedback] =
    Decoder.decodeString.emap {
      case s if s == objectName(GuessNumberGameFeedback.Lower)   => Right(GuessNumberGameFeedback.Lower)
      case s if s == objectName(GuessNumberGameFeedback.Greater) => Right(GuessNumberGameFeedback.Greater)
      case other => Left(s"Unsupported feedback value: $other")
    }

  // implicit val guessNumberGameFeedbackEncoder: Encoder[GuessNumberGameFeedback] = deriveConfiguredEncoder[GuessNumberGameFeedback]
}