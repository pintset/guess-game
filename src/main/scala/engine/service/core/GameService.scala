package engine.service.core

import engine.service.core.GamePlay.GamePlayWithView
import engine.service.feedback.GuessAnalyzer

//trait GamePlayFactory[F[_], G, R] {
//  def buildGamePlay(secret: G, numberOfAttempts: Int, guessAnalyzer): F[GamePlay[F, G, R]]
//}

//trait GamePlayWithViewFactory[F[_], G, R, V] {
//  def buildGamePlay(secret: G): F[GamePlayWithView[F, G, R, V]]
//}

trait GameService[F[_], S, G, R] {
  def createGame(settings: S): F[GamePlay[F, G, R]]
}