package game.common

import engine.core.domain.result.GuessResult
import engine.core.programs.GuessGame
import engine.feedback.domain.result.GuessResultWithFeedback
import game.common.distributed.codecs.circe.{FeedbackDto, GuessResultDto}

object GameResultType {
  type Domain[G, FB] = GuessResultWithFeedback[GuessResult[G], FB]
  type Dto[G, FB] = GuessResultWithFeedback[GuessResultDto[G], FeedbackDto[FB]]
}

// С — GameService
object GameType {
  type GameType[C[_[_], _, _, _], F[_], S, G, FB, R[_, _]] = C[F, S, G, R[G, FB]]

  type Domain[C[_[_], _, _, _], F[_], S, G, FB] = GameType[C, F, S, G, FB, GameResultType.Domain]
  type Dto[C[_[_], _, _, _], F[_], S, G, FB] = GameType[C, F, S, G, FB, GameResultType.Dto]

  sealed trait Remote
  type RemoteGuessGame[F[_], S, G, R] = GuessGame[F, S, G, R] with Remote
}