package game.number.domain

sealed abstract class NumberGameFeedback

object NumberGameFeedback {
  case object Lower   extends NumberGameFeedback
  case object Greater extends NumberGameFeedback
}