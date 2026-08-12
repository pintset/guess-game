package game.number.standalone.common

object Validations {
  def int(s: String): Either[String, Int] =
    s
      .toIntOption
      .toRight(s"Failed to parse integer: $s")
}
