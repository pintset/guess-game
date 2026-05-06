package engine.service.feedback

import cats._
import cats.effect.std.Console
import cats.implicits._
import cats.mtl.Ask
import engine.service.core.{GameStatus, GameTerminal}

//object GameTerminal {
//  def make[F[_]: Monad: Console: Ask[*[_], Feedback], Guess, GR, Feedback](
//      gameTerminal: GameTerminal[F, Guess, GR])(
//      implicit gameStatus: GameStatus[GR],
//      feedbackShow: Show[Feedback]): GameTerminal[F, Guess, GR] = new GameTerminal[F, Guess, GR] {
//    override def getNextGuess: F[Guess] =
//      gameTerminal.getNextGuess
//
//    override def showGuessResult(guessResult: GuessResult): F[Unit] =
//      if (gameStatus.gameIsFinished(guessResult))
//        gameTerminal.showGuessResult(guessResult)
//      else
//        Ask.ask >>= { feedback => Console[F].println(feedback.show) }
//  }
//}