package game.number.distributed.codecs

import cats.{Applicative, Id}
import cats.data.NonEmptyChainImpl.catsDataInstancesForNonEmptyChainBinCompat1
import cats.implicits.{catsSyntaxApplicativeId, catsSyntaxFoldOps, toBifunctorOps}
import game.common.distributed.codecs.{UnsafeEncoder, ValidatedEncoder}
import game.number.distributed.dto.NumberGameSettingsDto
import game.number.domain.{Guess, NumberGameFeedback, NumberGameSettings}

object dto {
  implicit def settingsToDomainEncoder[F[_]: Applicative]: ValidatedEncoder[F, Any, NumberGameSettingsDto, NumberGameSettings] =
    new ValidatedEncoder[F, Any, NumberGameSettingsDto, NumberGameSettings] {
      def encode(validationParams: Any, dto: NumberGameSettingsDto): F[Either[String, NumberGameSettings]] =
        NumberGameSettings.make(dto.minNumber, dto.maxNumber, dto.maxNumberOfAttempts)
          .toEither
          .leftMap(_.mkString_("", "; ", ""))
          .pure[F]
    }

  implicit val settingsToDtoEncoder: UnsafeEncoder[NumberGameSettings, NumberGameSettingsDto] =
    new UnsafeEncoder[NumberGameSettings, NumberGameSettingsDto] {
      def encode(domain: NumberGameSettings): NumberGameSettingsDto =
        NumberGameSettingsDto(domain.minNumber.value, domain.maxNumber.value, domain.maxNumberOfAttempts)
    }

  ////

  // TODO Сделать Guess[A]?
  implicit def guessToDomainSafeEncoder[F[_]: Applicative]: ValidatedEncoder[F, NumberGameSettings, Int, Guess] =
    new ValidatedEncoder[F, NumberGameSettings, Int, Guess] {
      def encode(settings: NumberGameSettings, dto: Int): F[Either[String, Guess]] =
        Guess.make(settings, dto).pure[F]
    }

  implicit val guessToDomainEncoder: UnsafeEncoder[Int, Guess] =
    new UnsafeEncoder[Int, Guess] {
      def toDto(domain: Guess): Int =
        domain.value

      def encode(dto: Int): Guess =
        Guess.unsafeOf(dto)
    }

  implicit val guessToDtoEncoder: UnsafeEncoder[Guess, Int] =
    new UnsafeEncoder[Guess, Int] {
      def encode(domain: Guess): Int =
        domain.value
    }

  ////

  // identity codec
  implicit val feedbackToDomainEncoder: UnsafeEncoder[Option[NumberGameFeedback], Option[NumberGameFeedback]] =
    new UnsafeEncoder[Option[NumberGameFeedback], Option[NumberGameFeedback]] {
      def encode(feedbackOpt: Option[NumberGameFeedback]): Option[NumberGameFeedback] = feedbackOpt
    }
}