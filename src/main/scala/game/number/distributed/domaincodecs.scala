package game.number.distributed

import cats.Monad
import cats.implicits.{toFlatMapOps, toFunctorOps}
import engine.service.core.{GamePlay, GameService}

// T – Transfer Object
// D – Domain Object
trait SettingsCodec[D, T] {
  def toDomain(dto: T): Either[String, D]
  def toDto(domain: D): T
}

trait GuessCodec[S, D, T] {
  def toDomain(settings: S, dto: T): Either[String, D]
  def toDto(domain: D): T
}

trait ResultCodec[S, D, T] {
  def toDomain(settings: S, dto: T): Either[String, D]
  def toDto(domain: D): T
}