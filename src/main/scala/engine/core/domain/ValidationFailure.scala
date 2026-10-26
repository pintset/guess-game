package engine.core.domain

import cats.Show

import scala.util.control.NoStackTrace

case class ValidationFailure(message: String) extends NoStackTrace

object ValidationFailure {
  implicit val validationFailureShow: Show[ValidationFailure] = Show.show(_.message)
}
