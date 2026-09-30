package game.number.distributed.codecs

import cats.implicits.toFunctorOps
import game.number.distributed.dto.NumberGameSettingsDto
import game.number.domain.NumberGameFeedback
import io.circe.{Codec, Decoder, Encoder}
import io.circe.generic.semiauto.deriveCodec

object circe {
  import game.common.distributed.codecs.common._

  implicit val settingsCodec: Codec[NumberGameSettingsDto] = deriveCodec[NumberGameSettingsDto]

  implicit val numberGameFeedbackDecoder: Decoder[NumberGameFeedback] =
    decodeLeaf(NumberGameFeedback.Lower).widen or decodeLeaf(NumberGameFeedback.Greater).widen

  implicit val numberGameFeedbackEncoder: Encoder[NumberGameFeedback] =
    Encoder.instance(encodeLeaf)
}