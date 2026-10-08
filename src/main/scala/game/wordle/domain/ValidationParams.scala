package game.wordle.domain

import io.circe.{Codec, Decoder, Encoder}
import io.circe.generic.semiauto.{deriveCodec, deriveDecoder, deriveEncoder}

case class ValidationParams(
  wordLength: Int,
  alphabet: Set[Char],
  allowedWords: Set[String]
)

object ValidationParams {
  implicit val codec: Codec[ValidationParams] = deriveCodec[ValidationParams]
}