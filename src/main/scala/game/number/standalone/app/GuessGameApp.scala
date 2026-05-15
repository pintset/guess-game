package game.number.standalone.app

import cats.{Eq, Monad, Show}
import cats.effect.kernel.Sync
import cats.effect.std.Console
import cats.mtl.Stateful
import engine.core.domain
import engine.service.core.{GameContext, GameContextBuilder, GamePlayBuilder, GameSecretGenerator, GameService, GameStatus}
import game.number.standalone.app.Configuration.AppState
import engine.core.syntax._
import engine.service.core


//class DefaultGuessGameApp[GS, GT: Eq](val parser: String => GT, settings: GameSettings[MyF[GT, *], GS], secretGenerator: GameSecretGenerator[MyF[GT, *], GT, GS]) extends engine.core.GuessGameApp[MyF[GT, *]] {
//  override implicit def F: Monad[MyF[GT, *]] = IndexedStateT.catsDataMonadForIndexedStateT[IO, AppState[GT]]
//
//  override type Settings = GS
//  override type Guess = GT
//  override type GuessResult = domain.GuessResult[Guess]
//
//  override def gameSettings: GameSettings[MyF[Guess, *], Settings] = settings
//
//  val gameContextBuilder: GameContextBuilder[MyF[GT, *], GS, GameContext[GT]] =
//    GameContextBuilder.make[MyF[Guess, *], Settings, Guess](secretGenerator)
//
//  val gamePlayBuilder: GamePlayBuilder[MyF[GT, *], GameContext[GT], GT, GuessResult] = {
//    implicit val gamesState: Stateful[MyF[Guess, *], GameSessionState[GamePlayState[Guess]]] = Stateful[MyF[Guess, *], AppState[Guess]].zoom(_.gameSessions) { (appState, gameSessionState) =>
//      appState.copy(gameSessions = gameSessionState)
//    }
//
//    core.GamePlayBuilder.make[MyF[Guess, *], Guess]
//  }
//
//  override val gameService: GameService[MyF[Guess, *], Settings, Guess, GuessResult] =
//    GameService.make(gameContextBuilder, gamePlayBuilder)
//
//  override val terminal: core.GameTerminal[MyF[Guess, *], Guess, GuessResult] =
//    core.GameTerminal.make[MyF[Guess, *], Guess, GuessResult](parser)
//
//  override implicit val gameStatus: GameStatus[GuessResult] = new GameStatus[GuessResult] {
//    override def gameIsFinished(guessResult: GuessResult): Boolean =
//      guessResult.gameIsFinished
//  }
//}

// type MyF[GT, A] = StateT[IO, AppState[GT], A]

//abstract class GuessGameApp[F[_]: Sync: Console: Stateful[*[_], AppState[Guess]], Guess: Eq] extends engine.core.GuessGameApp[F, Guess, domain.GuessResult[Guess]] {
//  override implicit val F: Monad[F] = implicitly
//
//  def parser: String => Guess
//  def secretGenerator: GameSecretGenerator[F, Guess, Settings]
//
//  val gameContextBuilder: GameContextBuilder[F, Settings, GameContext[Guess]] =
//    GameContextBuilder.make(secretGenerator)
//
//  val gamePlayBuilder: GamePlayBuilder[F, GameContext[Guess], Guess, domain.GuessResult[Guess]] = {
//    implicit val gamesState = Stateful[F, AppState[Guess]].zoom(_.gameSessions) { (appState, gameSessionState) =>
//      appState.copy(gameSessions = gameSessionState)
//    }
//
//    GamePlayBuilder.make[F, Guess]
//  }
//
//  override val gameService: core.GameService[F, Settings, Guess, domain.GuessResult[Guess]] =
//    GameService.make(gameContextBuilder, gamePlayBuilder)
//
//  override val terminal: core.GameTerminal[F, Guess, domain.GuessResult[Guess]] =
//    core.GameTerminal.make[F, Guess, domain.GuessResult[Guess]](parser)
//
//  override implicit val gameStatus: GameStatus[domain.GuessResult[Guess]] = new GameStatus[domain.GuessResult[Guess]] {
//    override def gameIsFinished(guessResult: domain.GuessResult[Guess]): Boolean =
//      guessResult.gameIsFinished
//  }
//}