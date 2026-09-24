package game.number.apps.distributed

import cats.data.NonEmptyChainImpl.catsDataInstancesForNonEmptyChainBinCompat1
import cats.implicits.{catsSyntaxFoldOps, toBifunctorOps, toFunctorOps, toTraverseOps}
import engine.core.domain.result.GuessResult
import engine.feedback.domain.result.GuessResultWithFeedback
import game.common.distributed.codecs.{FeedbackDto, GuessResultDto}
import game.common.distributed.{GuessCodec, ResultCodec, ResultCodecs, SettingsCodec}
import game.number.domain.{Guess, GuessNumberGameFeedback, GuessNumberGameSettings}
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

  // identity codec
  implicit val feedbackCodec = new ResultCodec[GuessNumberGameSettings, Option[GuessNumberGameFeedback], Option[GuessNumberGameFeedback]] {
    def toDomain(settings: GuessNumberGameSettings, dto: Option[GuessNumberGameFeedback]): Either[String, Option[GuessNumberGameFeedback]] =
      Right(dto)

    def toDto(domain: Option[GuessNumberGameFeedback]): Option[GuessNumberGameFeedback] =
      domain
  }

//  import ResultCodecs._
  // implicit val resultCodec = ResultCodecs.guessResultCodecWithFeedback[GuessNumberGameSettings, GuessResult[Guess], GuessResultDto[Int], Option[GuessNumberGameFeedback], FeedbackDto[Option[GuessNumberGameFeedback]]]

  // Works
//  implicit def resultCodec[S, G, GT](implicit guessCodec: GuessCodec[S, G, GT]) =
//    ResultCodecs.guessResultCodecWithFeedback[S, GuessResult[G], GuessResultDto[GT], Option[GuessNumberGameFeedback], FeedbackDto[Option[GuessNumberGameFeedback]]]

  // Works but needs fbResultCodec with specific types
//  implicit def fbResultCodec[S, FB] = ResultCodecs.feedbackResultCodec[S, Option[FB]]
//  implicit def resultCodec[S, G, GT, FBT](implicit guessCodec: GuessCodec[S, G, GT], fbResultCodec: ResultCodec[S, Option[FBT], FeedbackDto[Option[FBT]]]) =
//    ResultCodecs.guessResultCodecWithFeedback[S, GuessResult[G], GuessResultDto[GT], Option[FBT], FeedbackDto[Option[FBT]]]

  // Not working
//  implicit def fbResultCodec[S, FB](implicit nonOption: ResultCodec[S, FB, FB]) = ResultCodecs.optionFeedbackResultCodec[S, FB, FB]
//  implicit def resultCodec[S, G, GT, FBT](implicit guessCodec: GuessCodec[S, G, GT], fbResultCodec: ResultCodec[S, Option[FBT], FeedbackDto[Option[FBT]]]) =
//    ResultCodecs.guessResultCodecWithFeedback[S, GuessResult[G], GuessResultDto[GT], Option[FBT], FeedbackDto[Option[FBT]]]

  // Not working
//  implicit def fbResultCodec[S, FB] = ResultCodecs.feedbackResultCodec[S, Option[FB]]
//  implicit def resultCodec[S, G, GT, FBT](implicit guessCodec: GuessCodec[S, G, GT], fbResultCodec: ResultCodec[S, Option[FBT], Option[FeedbackDto[FBT]]]) =
//    ResultCodecs.guessResultCodecWithFeedback[S, GuessResult[G], GuessResultDto[GT], Option[FBT], Option[FeedbackDto[FBT]]]

//  // Скорее всего, вместо кодека result кодек, было бы здорово, если бы я мог объявить два частных кодека — resultCodec, и fbCodec, их которых должен построиться
//  // финальный кодек
//  // Именно этот кодек частный, потому что здесь уже задан Option
//  implicit def resultCodec[S, G, GT, FBT](implicit guessCodec: GuessCodec[S, G, GT], fbResultCodec: ResultCodec[S, Option[FBT], FeedbackDto[Option[FBT]]]) =
//    ResultCodecs.guessResultCodecWithFeedback[S, GuessResult[G], GuessResultDto[GT], Option[FBT], FeedbackDto[Option[FBT]]]

  //////
  // implicit val finalFbCodec = ResultCodecs.feedbackResultCodec
  import ResultCodecs.feedbackResultCodec
  import ResultCodecs.guessResultCodec
//  implicit def resultCodec[S, G, GT, FBT](implicit guessCodec: GuessCodec[S, G, GT], fbResultCodec: ResultCodec[S, Option[FBT], FeedbackDto[Option[FBT]]]) =
//    ResultCodecs.guessResultCodecWithFeedback[S, GuessResult[G], GuessResultDto[GT], Option[FBT], FeedbackDto[Option[FBT]]]

//  implicit def resultCodec[S, G, GT, FB, FBT](implicit guessCodec: GuessCodec[S, G, GT], fbResultCodec: ResultCodec[S, Option[FB], FeedbackDto[Option[FBT]]]) =
//    ResultCodecs.guessResultCodecWithFeedback[S, GuessResult[G], GuessResultDto[GT], Option[FB], FeedbackDto[Option[FBT]]]

//  implicit def resultCodec[S, G, GT, FB, FBT](implicit
//    guessCodec: GuessCodec[S, G, GT],
//    fbResultCodec: ResultCodec[S, FB, FBT] // <-- Абсолютно гибкий тип фидбека!
//  ): ResultCodec[
//    S,
//    GuessResultWithFeedback[GuessResult[G], FB],
//    GuessResultWithFeedback[GuessResultDto[GT], FBT]
//  ] = ResultCodecs.guessResultCodecWithFeedback[S, GuessResult[G], GuessResultDto[GT], FB, FBT]

  // implicit val resultCodec = ResultCodecs.guessResultCodecWithFeedback
}
