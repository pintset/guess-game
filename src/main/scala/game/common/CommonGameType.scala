package game.common

import engine.core.domain.GuessResult
import engine.feedback.domain.GuessResultWithFeedback
import game.common.distributed.codecs.{FeedbackDto, GuessResultDto}

object CommonGameType {
  type Domain[C[_[_], _, _, _], F[_], S, G, FB] = C[F, S, G, GuessResultWithFeedback[GuessResult[G], FB]]
  type Dto[C[_[_], _, _, _], F[_], S, G, FB] = C[F, S, G, GuessResultWithFeedback[GuessResultDto[G], FeedbackDto[FB]]]
}