package engine.service.feedback

import cats._
import cats.implicits._
import cats.mtl.Ask
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core.GamePlay.GamePlayState
import engine.service.core.{GamePlay, GamePlayBuilder}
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

// GamePlayWithFeedbackBuilder
//object GamePlayBuilder {
//  def make[F[_]: Monad, G, R, FB](
//    gamePlayBuilder: GamePlayBuilder[F, G, R, GamePlayState[G], GameContext[G]],
//    analyzer: GuessAnalyzer[G, FB]): GamePlayBuilder[F, G, GuessResultWithFeedback[R, FB], GamePlayState[G], GameContext[G]] = new GamePlayBuilder[F, G, GuessResultWithFeedback[R, FB], GamePlayState[G], GameContext[G]] {
//
//    def buildGamePlay(gameContext: GameContext[G]): F[GamePlay[F, G, GuessResultWithFeedback[R, FB], GamePlayState[G]]] =
//      gamePlayBuilder.buildGamePlay(gameContext).map { baseGamePlay =>
//        val feedbackGamePlay = feedback.GamePlay.make[F, G, R, FB](gameContext.answer, analyzer, baseGamePlay)
//
//        new GamePlay[F, G, GuessResultWithFeedback[R, FB], GamePlayState[G]] {
//          def makeGuess(guess: G): F[GuessResultWithFeedback[R, FB]] =
//            (baseGamePlay.makeGuess(guess), feedbackGamePlay.makeGuess(guess)).mapN(GuessResultWithFeedback.apply)
//
//          def snapshot: F[GamePlayState[G]] =
//            baseGamePlay.snapshot
//        }
//      }
//  }
//}