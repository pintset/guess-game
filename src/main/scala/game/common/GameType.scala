package game.common

import engine.core.domain.result.GuessResult
import engine.core.programs.GuessGame
import engine.feedback.domain.result.GuessResultWithFeedback
import game.common.distributed.codecs.circe.{FeedbackDto, GuessResultDto}

// С — GameService (or Container)
object GameType {
  type Domain[C[_[_], _, _, _], F[_], S, G, FB] = C[F, S, G, GuessResultWithFeedback[GuessResult[G], FB]]
  type Dto[C[_[_], _, _, _], F[_], S, G, FB] = C[F, S, G, GuessResultWithFeedback[GuessResultDto[G], FeedbackDto[FB]]]

  sealed trait Remote
  type RemoteGuessGame[F[_], S, G, R] = GuessGame[F, S, G, R] with Remote
}