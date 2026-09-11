package game.number.distributed

import cats.implicits.{catsSyntaxFoldOps, toBifunctorOps, toFunctorOps}
import game.common.distributed.{GuessCodec, SettingsCodec}
import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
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
