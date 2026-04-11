package client.app

import cats._
import cats.data.StateT
import cats.syntax._
import cats.effect._
import cats.effect.syntax._
import cats.implicits.{catsSyntaxFlatMapIdOps, toShow}
import client.app.Configuration.{AppOp, readEnv}
import client.app.Syntax._
import client.model.domain
import client.model.domain.{GuessFeedback, GuessResult}
import client.model.domain.GuessFeedback.Greater
import client.service.GamePlayService
import client.service.GameService.{GameServiceOp, GamesState}

object App {

//  def run(): AppOp[Unit] =
//    for {
//      // TODO Чтобы было меньше toAppOp, это всё можно сделать в рамках IO и потом целиком поднять to AppOp
//      _ <- IO.print("Enter min number: ").toAppOp
//      minNumber <- IO.readLine.map(_.toInt).toAppOp
//
//      _ <- IO.print("Enter max number: ").toAppOp
//      maxNumber <- IO.readLine.map(_.toInt).toAppOp
//
//      gameService <- readEnv
//    } yield ()

  ///

  case class InputSettings(minNumber: Int, maxNumber: Int)

  def readInputData: IO[InputSettings] =
    for {
      _ <- IO.print("Enter min number: ")
      minNumber <- IO.readLine.map(_.toInt)

      _ <- IO.print("Enter max number: ")
      maxNumber <- IO.readLine.map(_.toInt)
    } yield InputSettings(minNumber, maxNumber)

  ///

  // Int, это то во что ты парсишь строку. Потом там будет A
  // Строка — это raw data которая должна быть сконвертирована в домен
  case class NextGuessData(nextGuess: Int)

  def readGuess: IO[NextGuessData] =
    for {
      _ <- IO.print("Enter your next guess: ")
      guess <- IO.readLine.map(_.toInt)
    } yield NextGuessData(guess)

  // : GameServiceOp[Unit]
//  def gameStep(gamePlayService: GamePlayService[GameServiceOp], nextGuess: NextGuessData): GameServiceOp[Either[GuessResult, Int]] =
//     gamePlayService.guess(nextGuess.nextGuess)
//       .map {
//         case GuessResult.Equal => Right(nextGuess.nextGuess)
//         case guessResult => Left(guessResult)
//       }

//  def gameStep(gamePlayService: GamePlayService[GameServiceOp]): GameServiceOp[Either[GuessResult, Int]] =
//    for {
//      nextGuessData <- StateT.liftF(readGuess)
//      guessResult <- gamePlayService.guess(nextGuessData.nextGuess)
//    } yield guessResult match {
//      case GuessResult.Equal => Right(nextGuessData.nextGuess)
//      case guessResult => Left(guessResult)
//    }

  // Можно сделать show на GuessResult, рендерить его и таким образом показывать как String
//  def gameLoop(gamePlayService: GamePlayService[GameServiceOp])(implicit S: Show[GameResult]): GameServiceOp[GameResult] = {
//    for {
//      nextGuessData <- StateT.liftF(readGuess)
//      gameResult <- gamePlayService.guess(nextGuessData.nextGuess)
//      _ <- IO.println(S.show(gameResult))
//      x <- if (gameResult == GameResult.YouWon)
//          StateT.pure(gameResult)
//      else
//          gameLoop(gamePlayService)
//
//    } yield x
//  }

  def gameLoop(gamePlayService: GamePlayService[GameServiceOp, Int])(implicit guessResultShow: Show[GuessResult]): GameServiceOp[GuessResult] =
    StateT.liftF(readGuess)
      .flatMap { nextGuessData => gamePlayService.guess(nextGuessData.nextGuess) }
      .flatMap { guessResult =>
        StateT.liftF(IO.println(guessResult.show))
          .flatMap { _ =>
            guessResult match {
              case GuessResult.GameFinished(_) => StateT.pure(guessResult)
              case _ => gameLoop(gamePlayService)
            }
          }
      }

  def run(): AppOp[Unit] =
    for {
      env <- readEnv

      inputSettings <- readInputData.toAppOp
      gamePlayService <- env.gameService.createGame(inputSettings.minNumber, inputSettings.maxNumber).toAppOp
      _ <- {
        import env._
        gameLoop(gamePlayService).toAppOp
      }

    } yield ()
}
