package game.number.distributed.codecs

import cats.data.NonEmptyChainImpl.catsDataInstancesForNonEmptyChainBinCompat1
import cats.implicits.{catsSyntaxFoldOps, toBifunctorOps}
import game.common.distributed.codecs.{GuessCodec, ResultCodec, SettingsCodec}
import game.number.distributed.dto.NumberGameSettingsDto
import game.number.domain.{Guess, NumberGameFeedback, NumberGameSettings}

object dto {
  implicit val settingsCodec: SettingsCodec[NumberGameSettings, NumberGameSettingsDto] =
    new SettingsCodec[NumberGameSettings, NumberGameSettingsDto] {
      def toDomain(dto: NumberGameSettingsDto): Either[String, NumberGameSettings] =
        NumberGameSettings.make(dto.minNumber, dto.maxNumber, dto.maxNumberOfAttempts)
          .toEither
          .leftMap(_.mkString_("", "; ", ""))

      def toDto(domain: NumberGameSettings): NumberGameSettingsDto =
        NumberGameSettingsDto(domain.minNumber.value, domain.maxNumber.value, domain.maxNumberOfAttempts)
    }

  // TODO Сделать Guess[A]?
  implicit val guessCodec: GuessCodec[NumberGameSettings, Guess, Int] =
    new GuessCodec[NumberGameSettings, Guess, Int] {
      def toDomain(settings: NumberGameSettings, dto: Int): Either[String, Guess] =
        Guess.make(settings, dto)

      def toDto(domain: Guess): Int =
        domain.value
    }

  // identity codec
  implicit val feedbackCodec: ResultCodec[NumberGameSettings, Option[NumberGameFeedback], Option[NumberGameFeedback]] =
    new ResultCodec[NumberGameSettings, Option[NumberGameFeedback], Option[NumberGameFeedback]] {
      def toDomain(
        settings: NumberGameSettings,
        dto: Option[NumberGameFeedback]
      ): Either[String, Option[NumberGameFeedback]] = Right(dto)

      def toDto(domain: Option[NumberGameFeedback]): Option[NumberGameFeedback] =
        domain
    }
}