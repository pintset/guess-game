package game.number.distributed

import cats.implicits.{catsSyntaxFoldOps, toBifunctorOps, toFunctorOps}
import engine.core.domain.GuessResult
import engine.feedback.domain.GuessResultWithFeedback
import game.common.distributed.codecs.{FeedbackDto, GuessResultDto}
import game.common.distributed.{GuessCodec, ResultCodec, ResultCodecs, SettingsCodec}
import game.number.common.domain.{Guess, GuessNumberGameFeedback, GuessNumberGameSettings}
import io.circe.{Codec, Decoder, Encoder}
// import io.circe.generic.auto._
import io.circe.generic.semiauto.deriveCodec

object game_specific_codecs {
  import game.common.distributed.common._

  final case class GuessNumberGameSettingsDto(minNumber: Int, maxNumber: Int, maxNumberOfAttempts: Int)

  implicit val settingsCodec: Codec[GuessNumberGameSettingsDto] = deriveCodec[GuessNumberGameSettingsDto]

  implicit val guessNumberGameFeedbackDecoder: Decoder[GuessNumberGameFeedback] =
    decodeLeaf(GuessNumberGameFeedback.Lower).widen or decodeLeaf(GuessNumberGameFeedback.Greater).widen

  implicit val guessNumberGameFeedbackEncoder: Encoder[GuessNumberGameFeedback] =
    Encoder.instance(encodeLeaf)
}

object game_specific_domain_codecs {
  import game_specific_codecs.GuessNumberGameSettingsDto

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

  import ResultCodecs._
  // implicit val resultCodec = ResultCodecs.guessResultCodecWithFeedback[GuessNumberGameSettings, GuessResult[Guess], GuessResultDto[Int], Option[GuessNumberGameFeedback], FeedbackDto[Option[GuessNumberGameFeedback]]]

  // Works
//  implicit def resultCodec[S, G, GT](implicit guessCodec: GuessCodec[S, G, GT]) =
//    ResultCodecs.guessResultCodecWithFeedback[S, GuessResult[G], GuessResultDto[GT], Option[GuessNumberGameFeedback], FeedbackDto[Option[GuessNumberGameFeedback]]]

  // Works but needs fbResultCodec with specific types
  import ResultCodecs._
  implicit def fbResultCodec[S, FB] = ResultCodecs.feedbackResultCodec[S, Option[FB]]
  implicit def resultCodec[S, G, GT, FBT](implicit guessCodec: GuessCodec[S, G, GT], fbResultCodec: ResultCodec[S, Option[FBT], FeedbackDto[Option[FBT]]]) =
    ResultCodecs.guessResultCodecWithFeedback[S, GuessResult[G], GuessResultDto[GT], Option[FBT], FeedbackDto[Option[FBT]]]

//  implicit val resultCodec: ResultCodec[GuessNumberGameSettings, GuessResultWithFeedback[GuessResult[Guess], Option[GuessNumberGameFeedback]], GuessResultWithFeedback[GuessResultDto[Int], FeedbackDto[Option[GuessNumberGameFeedback]]]] =
//    ResultCodecs.guessResultCodecWithFeedback

  // implicit val resultCodec = ResultCodecs.guessResultCodecWithFeedback
}
