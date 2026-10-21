package game.wordle.distributed.codecs

import game.wordle.distributed.dto.WordleSettingsDto
import io.circe.Codec
import io.circe.generic.semiauto.deriveCodec

object circe {
  implicit val settingsCodec: Codec[WordleSettingsDto] = deriveCodec[WordleSettingsDto]
}