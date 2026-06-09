package engine.service.feedback

import cats._
import cats.implicits._
import cats.mtl.Ask
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core.GamePlay.GamePlayState
import engine.service.core.{GameContext, GamePlay, GamePlayBuilder}
import engine.service.feedback

// TODO Привязка к GameContext из-за ответа (Answer). Причём к конкретному типу
//object GamePlayBuilder {
//  def make[F[_]: Monad, Guess, GuessResult, GFeedback](
//                                                        gamePlayBuilder: GamePlayBuilder[F, GameContext[Guess], Guess, GuessResult],
//                                                        feedbackProviderBuilder: Guess => GuessFeedbackGenerator[F, Guess, GuessResult, GFeedback]): GamePlayBuilder[F, GameContext[Guess], Guess, GuessResultWithFeedback[GuessResult, GFeedback]] = new GamePlayBuilder[F, GameContext[Guess], Guess, GuessResultWithFeedback[GuessResult, GFeedback]] {
//    override def buildGamePlay(gameContext: GameContext[Guess]): F[GamePlay[F, Guess, GuessResultWithFeedback[GuessResult, GFeedback]]] =
//      gamePlayBuilder.buildGamePlay(gameContext).map { gamePlay =>
//        val feedbackProvider = feedbackProviderBuilder(gameContext.answer)
//        feedback.GamePlay.make(gamePlay, feedbackProvider)
//      }
//  }
//}

object GamePlayBuilder {
  def make[F[_]: Ask[*[_], GamePlayState[Guess]]: Monad, Guess, GuessResult, GFeedback](
    gamePlayBuilder: GamePlayBuilder[F, Guess, GuessResult, GameContext[Guess]],
    analyzer: GuessAnalyzer[Guess, GFeedback]): GamePlayBuilder[F, Guess, GuessResultWithFeedback[GuessResult, GFeedback], GameContext[Guess]] = new GamePlayBuilder[F, Guess, GuessResultWithFeedback[GuessResult, GFeedback], GameContext[Guess]] {
    override def buildGamePlay(gameContext: GameContext[Guess]): F[GamePlay[F, Guess, GuessResultWithFeedback[GuessResult, GFeedback]]] =
      gamePlayBuilder.buildGamePlay(gameContext).map { baseGamePlay =>
        val feedbackGamePlay = feedback.GamePlay.make[F, Guess, GFeedback](gameContext.answer, analyzer)

        guess =>
          (baseGamePlay.makeGuess(guess), feedbackGamePlay.makeGuess(guess)).mapN(GuessResultWithFeedback.apply)
      }
  }
}