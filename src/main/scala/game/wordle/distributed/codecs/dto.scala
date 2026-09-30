package game.wordle.distributed.codecs

import fs2.io.file.Path
import game.common.distributed.codecs.{GuessCodec, ResultCodec, SettingsCodec}
import game.wordle.distributed.dto.WordleSettingsDto
import game.wordle.domain.WordleSettings

object dto {
  implicit val settingsCodec: SettingsCodec[WordleSettings, WordleSettingsDto] =
    new SettingsCodec[WordleSettings, WordleSettingsDto] {
      def toDomain(dto: WordleSettingsDto): Either[String, WordleSettings] =
        Right(
          WordleSettings(
            Path(dto.guessWordsPath),
            Path(dto.validWordsPath),
            dto.maxNumberOfAttempts
          )
        )

      def toDto(domain: WordleSettings): WordleSettingsDto =
        WordleSettingsDto(
          domain.guessWordsPath.toString,
          domain.validWordsPath.toString,
          domain.maxNumberOfAttempts
        )
    }

  // TODO Сделать Guess[A]?
  implicit val guessCodec: GuessCodec[WordleSettings, String, String] =
    new GuessCodec[WordleSettings, String, String] {
      def toDomain(settings: WordleSettings, dto: String): Either[String, String] =
        Right(dto)

      def toDto(domain: String): String =
        domain
    }

  // identity codec
  implicit val feedbackCodec: ResultCodec[WordleSettings, List[String], List[String]] =
    new ResultCodec[WordleSettings, List[String], List[String]] {
      def toDomain(
        settings: WordleSettings,
        dto: List[String]
      ): Either[String, List[String]] = Right(dto)

      def toDto(domain: List[String]): List[String] =
        domain
    }
}