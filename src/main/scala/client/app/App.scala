package client.app

import cats._
import cats.implicits._
import cats.effect._
import cats.effect.implicits._
import cats.data.StateT
import cats.mtl.Ask
import client.app.Configuration.{AppOp, Guess, MyComposedF, readEnv}
import client.app.Syntax._
import client.model.domain
import client.model.domain.{GameSettings, GuessFeedback, GuessResult}
import client.model.domain.GuessFeedback.Greater
import client.service.{GamePlayService, GameTerminal}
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

  // Int, это то во что ты парсишь строку. Потом там будет A
  // Строка — это raw data которая должна быть сконвертирована в домен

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

//  def gameLoop(gamePlayService: GamePlayService[GameServiceOp, Int])(implicit guessResultShow: Show[GuessResult]): GameServiceOp[GuessResult] =
//    StateT.liftF(readGuess)
//      .flatMap { nextGuessData => gamePlayService.guess(nextGuessData.nextGuess) }
//      .flatMap { guessResult =>
//        StateT.liftF(IO.println(guessResult.show))
//          .flatMap { _ =>
//            guessResult match {
//              case GuessResult.GameFinished(_) => StateT.pure(guessResult)
//              case _ => gameLoop(gamePlayService)
//            }
//          }
//      }
//
//  def run(): AppOp[Unit] =
//    for {
//      env <- readEnv
//
//      gameSettings <- env.gameSettingsProvider.getSettings().toAppOp
//      gamePlayService <- env.gameService.createGame(gameSettings).toAppOp
//      _ <- {
//        import env._
//        gameLoop(gamePlayService).toAppOp
//      }
//
//    } yield ()

  def gameLoop[F[_]: Monad, Guess](terminal: GameTerminal[F, Guess, GuessResult[Guess]], gamePlay: GamePlayService[F, Guess]): F[GuessResult[Guess]] =
    terminal.getNextGuess
      .flatMap(gamePlay.guess)
      .flatTap(terminal.showGuessResult)
      .iterateUntil(_.gameIsFinished)

  // def program[F[_]: Ask[*[_], Services[F, GuessSettings, Guess]]: Monad, GuessSettings, Guess]: F[GuessResult[Guess]] =

  def program[F[_]: Monad, GuessSettings, Guess](implicit ask: Ask[F, Services[F, GuessSettings, Guess]]): F[GuessResult[Guess]] = {
    ask.ask >>= { env =>
      for {
        settings <- env.gameSettingsProvider.getSettings
        gamePlayService <- env.gameService.createGame(settings)

        guessResult <- gameLoop[F, Guess](env.gameTerminal, gamePlayService)
      } yield guessResult
    }
  }

  def run(): MyComposedF[GuessResult[Guess]] = {
    program[MyComposedF, Configuration.Settings, Configuration.Guess]
  }
}
