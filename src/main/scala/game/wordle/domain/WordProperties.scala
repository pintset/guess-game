package game.wordle.domain

import io.circe.Codec
import io.circe.generic.semiauto.deriveCodec

case class WordProperties(
  wordLength: Int,
  alphabet: Set[Char],
  allowedWords: Set[String]
)

object WordProperties {
  implicit val codec: Codec[WordProperties] = deriveCodec[WordProperties]
}