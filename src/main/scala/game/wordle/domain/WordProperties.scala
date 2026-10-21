package game.wordle.domain

import io.circe.{Codec, Decoder, Encoder}
import io.circe.generic.semiauto.{deriveCodec, deriveDecoder, deriveEncoder}

case class WordProperties(
  wordLength: Int,
  alphabet: Set[Char],
  allowedWords: Set[String]
)

object WordProperties {
  implicit val codec: Codec[WordProperties] = deriveCodec[WordProperties]
}