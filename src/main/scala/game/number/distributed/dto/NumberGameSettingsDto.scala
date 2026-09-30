package game.number.distributed.dto

final case class NumberGameSettingsDto(
  minNumber: Int,
  maxNumber: Int,
  maxNumberOfAttempts: Int
)