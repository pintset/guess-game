package game.wordle.distributed.codecs

import fs2.io.file.Path
import game.common.distributed.codecs.{GuessCodec, ResultCodec, SettingsCodec}
import game.wordle.distributed.dto.WordleSettingsDto
import game.wordle.domain.{Guess, ValidationParams, WordleSettings}

object dto {
  implicit val settingsCodec: SettingsCodec[WordleSettings, WordleSettingsDto] =
    new SettingsCodec[WordleSettings, WordleSettingsDto] {
      def toDomain(dto: WordleSettingsDto): Either[String, WordleSettings] =
        Right(
          WordleSettings(
            dto.language,
            dto.maxNumberOfAttempts
          )
        )

      def toDto(domain: WordleSettings): WordleSettingsDto =
        WordleSettingsDto(
          domain.language,
          domain.maxNumberOfAttempts
        )
    }

  // TODO Сделать Guess[A]?
  // TODO (Do I need validation ad codec level?) Considering that server cannot send back anything wrong back
  // На клиенте нет необходимости в том, чтобы
  implicit val guessCodec: GuessCodec[WordleSettings, Guess, String] =
    new GuessCodec[WordleSettings, Guess, String] {
      def toDomainUnsafe(dto: String): Guess =
        Guess.unsafeOf(dto)

      def toDomain(settingsCodec: WordleSettings, dto: String): Either[String, Guess] =
        Right(Guess.unsafeOf(dto))

      def toDto(domain: Guess): String =
        domain.value
    }

  // identity codec
  implicit val feedbackCodec: ResultCodec[ValidationParams, List[String], List[String]] =
    new ResultCodec[ValidationParams, List[String], List[String]] {
      def toDomain(
        params: ValidationParams,
        dto: List[String]
      ): Either[String, List[String]] = Right(dto)

      def toDto(domain: List[String]): List[String] =
        domain
    }
}