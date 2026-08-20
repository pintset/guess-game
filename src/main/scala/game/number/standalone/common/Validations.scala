package game.number.standalone.common

object Validations {
  def int(s: String): Either[String, Int] =
    s
      .toIntOption
      .toRight(s"Failed to parse integer: $s")

  def intIsInsideBounds(min: Int, max: Int)(n: Int): Either[String, Int] =
    Either.cond(n >= min && n <= max, n, s"Provided number $n is out of bounds: [$min, $max]")

  def intsAreOrdered(x: Int, y: Int): Either[String, Unit] =
    Either.cond(x < y, (), s"$x is expected to be less than $y")

  def enoughDistance(x: Int, y: Int, d: Int): Either[String, Unit] = {
    val diff = Math.abs(y - x)
    Either.cond(diff >= d, (), s"The distance between numbers $x and $y is $diff. Expected: $d")
  }
}
