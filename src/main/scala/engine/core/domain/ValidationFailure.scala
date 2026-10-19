package engine.core.domain

import scala.util.control.NoStackTrace

case class ValidationFailure(message: String) extends NoStackTrace
