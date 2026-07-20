package engine.service.core

import engine.service.core.GamePlay.GamePlayWithView

trait GamePlayBuilder[F[_], G, R, C] {
  def buildGamePlay(gameContext: C): F[GamePlay[F, G, R]]
}

trait GamePlayFactory[F[_], G, R] {
  def buildGamePlay(secret: G): F[GamePlay[F, G, R]]
}

trait GamePlayWithViewFactory[F[_], G, R, V] {
  def buildGamePlay(secret: G): F[GamePlayWithView[F, G, R, V]]
}

trait GameService[F[_], G, R] {
  def createGame: F[GamePlay[F, G, R]]
}