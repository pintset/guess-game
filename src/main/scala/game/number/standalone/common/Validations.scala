package game.number.standalone.common

object Validations {
  def int(s: String): Either[String, Int] =
    s
      .toIntOption
      .toRight(s"Failed to parse integer: $s")

  def intIsInsideBounds(min: Int, max: Int)(n: Int): Either[String, Int] =
    if (n >= min && n <= max) Right(n)
    else Left(s"Provided number is out of bounds: [$min, $max]")
}
