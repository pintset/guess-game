package game.wordle.distributed.dto

import io.circe.Codec
import io.circe.generic.semiauto.deriveCodec

case class WordPropertiesRequest(
  language: String
)

object WordPropertiesRequest {
  implicit val codec: Codec[WordPropertiesRequest] = deriveCodec[WordPropertiesRequest]
}