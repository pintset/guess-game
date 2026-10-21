package game.wordle.distributed.codecs

import cats.Functor
import cats.effect.Concurrent
import cats.effect.implicits.genConcurrentOps_
import cats.implicits.toFunctorOps
import game.common.distributed.codecs.{UnsafeEncoder, ValidatedEncoder}
import game.wordle.common.Validations
import game.wordle.distributed.dto.WordleSettingsDto
import game.wordle.domain.{Guess, WordProperties, WordleSettings}
import game.wordle.services.{SupportedLanguages, WordPropertiesService}

object unsafeEncoders {
  implicit val settingsToDtoEncoder: UnsafeEncoder[WordleSettings, WordleSettingsDto] =
    domain => WordleSettingsDto(
      domain.language,
      domain.maxNumberOfAttempts
    )

  // TODO Сделать Guess[A]?
  // TODO (Do I need validation ad codec level?) Considering that server cannot send back anything wrong back
  implicit val guessToDtoEncoder: UnsafeEncoder[Guess, String] =
    domain => domain.value

  implicit val guessToDomainEncoder: UnsafeEncoder[String, Guess] =
    dto => Guess.unsafeOf(dto)

  // TODO Unify
  implicit val feedbackEncoder: UnsafeEncoder[List[String], List[String]] =
    identity
}

object safeEncoders {
  def settingsToDomainEncoder[F[_]: Concurrent](
    languages: SupportedLanguages[F]
  ): F[ValidatedEncoder[F, Any, WordleSettingsDto, WordleSettings]] =
    languages.getSupportedLanguages
      .memoize
      .map { supportedLanguagesF =>
        new ValidatedEncoder[F, Any, WordleSettingsDto, WordleSettings] {
          def encode(params: Any, settingsDto: WordleSettingsDto): F[Either[String, WordleSettings]] =
            supportedLanguagesF.map { supportedLanguages =>
              Validations.isSupportedLanguage(supportedLanguages, settingsDto.language).map { language =>
                WordleSettings(language, settingsDto.maxNumberOfAttempts)
              }
            }
        }
      }

  def guessToDomainSafeEncoder[F[_]: Functor](
    wordPropertiesService: WordPropertiesService[F]
  ): ValidatedEncoder[F, WordleSettings, String, Guess] = (settings, guess) =>
    wordPropertiesService.getWordProperties(settings.language)
      .map { params => Guess.make(params, guess) }
}