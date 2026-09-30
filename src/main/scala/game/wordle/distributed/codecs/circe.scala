package game.wordle.distributed.codecs

import game.wordle.distributed.dto.WordleSettingsDto
import game.wordle.domain.WordleSettings
import io.circe.{Codec, Decoder, Encoder}
import io.circe.generic.semiauto.{deriveCodec, deriveDecoder, deriveEncoder}

object circe {
  // import game.common.distributed.codecs.common._

  implicit val settingsCodec: Codec[WordleSettingsDto] = deriveCodec[WordleSettingsDto]

  // implicit val wordleFeedbackDecoder: Decoder[List[String]] = deriveDecoder[List[String]]

  // implicit val wordleFeedbackEncoder: Encoder[List[String]] = deriveEncoder[List[String]]
}