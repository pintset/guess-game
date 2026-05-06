package engine.service.feedback

//import cats._
//import cats.implicits._
//import engine.service.core.GameSession
//
//object GameSession {
//  def make[F[_]: Monad, GameSettings, Guess](
//      gameSession: GameSession[F, GameSettings, Guess],
//      guessFeedbackProvider: GuessFeedbackGenerator[F, Guess]): GameSession[F, GameSettings, Guess] =
//    gameSettings =>
//      gameSession.create(gameSettings).map { gamePlayService =>
//        GamePlay.make(gamePlayService, guessFeedbackProvider)
//      }
//}