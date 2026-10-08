package game.wordle.distributed.dto

import game.common.distributed.dto.GameId
import io.circe.{Codec, Decoder, Encoder}
import io.circe.generic.semiauto.{deriveCodec, deriveDecoder, deriveEncoder}

case class ValidationParamsRequest(
  language: String,
  gameId: GameId
)

object ValidationParamsRequest {
  import game.common.distributed.codecs.circe.gameIdCodec

  implicit val codec: Codec[ValidationParamsRequest] = deriveCodec[ValidationParamsRequest]
}