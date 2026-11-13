package game.common.distributed.codecs

import cats.implicits.{toBifunctorOps, toFunctorOps}
import engine.core.domain.GameStatus
import engine.feedback.domain.result.GuessResultWithFeedback
import game.common.distributed.dto.{ErrorResponse, ErrorResponseWithStatus, GameId, GuessRequest, Message}
import io.circe.generic.semiauto.{deriveCodec, deriveDecoder, deriveEncoder}
import io.circe._
import io.circe.syntax.EncoderOps
import org.http4s.Status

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
object circe {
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
  final case class GuessResultDto[+G](result: GuessResultStatusDto, secret: Option[G])

  object GuessResultDto {
    implicit def gameStatus[G] = new GameStatus[GuessResultDto[G]] {
      def gameIsFinished(guessResult: GuessResultDto[G]): Boolean =
        guessResult.result != GuessResultStatusDto.AttemptsAvailable
    }

    implicit def guessResultDtoDecoder[G: Decoder]: Decoder[GuessResultDto[G]] = deriveDecoder[GuessResultDto[G]]
    implicit def guessResultDtoEncoder[G: Encoder]: Encoder[GuessResultDto[G]] = deriveEncoder[GuessResultDto[G]].mapJson(_.dropNullValues)
  }

  //

  case class FeedbackDto[FB](feedback: FB)
  object FeedbackDto {
    implicit def feedbackDtoDecoder[FB: Decoder]: Decoder[FeedbackDto[FB]] = deriveDecoder[FeedbackDto[FB]]
    implicit def feedbackDtoEncoder[FB: Encoder]: Encoder[FeedbackDto[FB]] = deriveEncoder[FeedbackDto[FB]].mapJson(_.dropNullValues)
  }

  //

//  implicit def resultWithFeedbackFlatDecoder[R: Decoder, FB: Decoder]: Decoder[GuessResultWithFeedback[R, FB]] =
//    Decoder
//      .instance { c =>
//        for {
//          dto <- c.as[R] // Читает result и secret прямо из корня JSON
//          fb  <- c.downField("feedback").as[FB]
//          // fb  <- c.as[FB]
//        } yield GuessResultWithFeedback(dto, fb)
//      }
//
//  implicit def resultWithFeedbackFlatEncoder[R: Encoder, FB: Encoder]: Encoder[GuessResultWithFeedback[R, FB]] =
//    Encoder
//      .instance[GuessResultWithFeedback[R, FB]] { r =>
//        val guessResultJson = Encoder[R].apply(r.guessResult).asObject.getOrElse(JsonObject.empty)
//        val feedbackJson    = Encoder[FB].apply(r.feedback)
//
//        Json.fromJsonObject(guessResultJson.add("feedback", feedbackJson))
//      }
//      .mapJson(_.dropNullValues)

  implicit def resultWithFeedbackFlatDecoder[R: Decoder, FB: Decoder]: Decoder[GuessResultWithFeedback[R, FB]] =
    Decoder
      .instance { c =>
        for {
          dto <- c.as[R] // Читает result и secret прямо из корня JSON
          fb  <- c.as[FB]
        } yield GuessResultWithFeedback(dto, fb)
      }

  implicit def resultWithFeedbackFlatEncoder[R: Encoder, FB: Encoder]: Encoder[GuessResultWithFeedback[R, FB]] =
    Encoder
      .instance[GuessResultWithFeedback[R, FB]] { r =>
        val guessResultJson = Encoder[R].apply(r.guessResult).asObject.getOrElse(JsonObject.empty)
        val feedbackJson    = Encoder[FB].apply(r.feedback).asObject.getOrElse(JsonObject.empty)

        Json.fromJsonObject(guessResultJson.deepMerge(feedbackJson))
      }
      .mapJson(_.dropNullValues)

  //

  // Distributed
  implicit val gameIdCodec: Codec[GameId] = Codec.forProduct1("gameId")(GameId)(_.uuid)
  implicit val errorResponseCodec: Codec[ErrorResponse] = deriveCodec

//  implicit def guessRequestCodec[A: Decoder: Encoder]: Codec[GuessRequest[A]] = deriveCodec[GuessRequest[A]]
  implicit def guessRequestDecoder[A: Decoder]: Decoder[GuessRequest[A]] = deriveDecoder[GuessRequest[A]]
  implicit def guessRequestEncoder[A: Encoder]: Encoder[GuessRequest[A]] = deriveEncoder[GuessRequest[A]]

  // Web Sockets
  implicit def encodeMessage[S: Encoder, G: Encoder]: Encoder[Message[S, G]] = Encoder.instance {
    case Right(guessRequest) => guessRequest.asJson
    case Left(settings) => settings.asJson
  }

  implicit def decodeMessage[S: Decoder, G: Decoder]: Decoder[Message[S, G]] =
    Decoder[GuessRequest[G]].map(Right.apply) or Decoder[S].map(Left.apply)

  implicit val statusDecoder: Decoder[Status] = Decoder.decodeInt.emap { code => Status.fromInt(code).leftMap(_.message) }
  implicit val statusEncoder: Encoder[Status] = Encoder.encodeInt.contramap[Status](_.code)
  implicit val errorResponseWithStatusCodec: Codec[ErrorResponseWithStatus] = deriveCodec
}