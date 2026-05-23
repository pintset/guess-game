package game.number.standalone.app

import cats._
import cats.data.StateT
import cats.implicits._
import cats.effect._
import cats.effect.std.Console
import cats.mtl.Stateful
import engine.core.domain
import engine.core.syntax._
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core.GamePlay.GamePlayState
import engine.service.core.{GameContextBuilder, GamePlay, GamePlayBuilder, GameSecretGenerator, GameService, GameSettings, GameStatus, GameTerminal, GuessParser, NewGameContext}
import engine.service.feedback.{GuessAnalyzer, GuessFeedbackGenerator}
import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
import game.number.standalone.service.{NumberGameGuessAnalyzer, NumberGameSecretGenerator, NumberGameSettings}

trait GuessGameApp[F[_], S, G, R] {
  implicit def F: Monad[F]

  def gameSettings: GameSettings[F, S]
  def gameService: GameService[F, S, G, R]
  def terminal: GameTerminal[F, G, R]

  implicit val gameStatus: GameStatus[R]

  private def play(game: GamePlay[F, G, R]): F[R] =
    terminal.getNextGuess
      .flatMap(game.makeGuess)
      .flatTap(terminal.showGuessResult)
      .iterateUntil(_.gameIsFinished)

  def run: F[R] =
    gameSettings.getSettings >>= gameService.createGame >>= play
}

trait HasContext[F[_], S, G, R, C] { // self: GuessGameApp[F, P] =>
  implicit def F: Monad[F]

  def gameContextBuilder: GameContextBuilder[F, S, C]
  def gamePlayBuilder: GamePlayBuilder[F, C, G, R]

  val gameService: GameService[F, S, G, R] = new GameService[F, S, G, R] {
    override def createGame(gameSettings: S): F[GamePlay[F, G, R]] = {
      gameContextBuilder.buildContext(gameSettings) >>= gamePlayBuilder.buildGamePlay
    }
  }
}

trait GuessGameWithContextApp[F[_], S, G, R, C] extends GuessGameApp[F, S, G, R] with HasContext[F, S, G, R, C]

object NewNewConfiguration {
  // Migrate answer to some internal ReaderT
  case class AppState[G](gamePlayState: GamePlayState[G])
  object AppState {
    def empty[GT]: AppState[GT] = AppState(GamePlayState.initial[GT])
  }

  // Пришлось добавить сеттинги в стейт
  // Нужно будет подумать, можно ли это обойти как-то.
  type MyF[G, A] = StateT[IO, AppState[G], A]
  type MyComposedF[A] = StateT[IO, AppState[Int], A]

  type GenericGuessGameWithContext[F[_], S, G] = GuessGameWithContextApp[F, S, G, domain.GuessResult[G], NewGameContext[G]]

  class StandaloneGuessGameApp[F[_]: Stateful[*[_], AppState[G]]: Sync: Console, S, G: Eq](
      parser: String => G,
      settings: GameSettings[F, S],
      secretGenerator: GameSecretGenerator[F, G, S]
    ) extends GenericGuessGameWithContext[F, S, G] {
    override implicit def F: Monad[F] = implicitly

    override val gameSettings: GameSettings[F, S] = settings

    override val gameContextBuilder: GameContextBuilder[F, S, NewGameContext[G]] =
      GameContextBuilder.newMake[F, S, G](secretGenerator)

    override val gamePlayBuilder: GamePlayBuilder[F, NewGameContext[G], G, domain.GuessResult[G]] = {
      implicit val gamePlayState: Stateful[F, GamePlayState[G]] = Stateful[F, AppState[G]].zoom(_.gamePlayState) { (appState, newGamePlayState) =>
        appState.copy(gamePlayState = newGamePlayState)
      }

      GamePlayBuilder.newMake[F, G]
    }

    implicit val guessParser: GuessParser[G] = parser(_)

    override val terminal: GameTerminal[F, G, domain.GuessResult[G]] =
      GameTerminal.make[F, G, domain.GuessResult[G]]

    override implicit val gameStatus: GameStatus[domain.GuessResult[G]] = new GameStatus[domain.GuessResult[G]] {
      override def gameIsFinished(guessResult: domain.GuessResult[G]): Boolean =
        guessResult.gameIsFinished
    }
  }

  type NumberGuessGameApp[F[_]] = GenericGuessGameWithContext[F, GuessNumberGameSettings, Int]

  val numberGuessGameApp: NumberGuessGameApp[MyF[Int, *]] =
    new StandaloneGuessGameApp(_.toInt, NumberGameSettings.make, NumberGameSecretGenerator.make)

  // TODO .withFeedback
  class GenericGuessGameWithFeedbackApp[F[_]: Sync: Console, S, G, R, FB](
      val baseApp: GuessGameWithContextApp[F, S, G, R, NewGameContext[G]],
      guessAnalyzer: GuessAnalyzer[G, FB]
    )(
      implicit val S: Show[GuessResultWithFeedback[R, FB]]
    ) extends GuessGameWithContextApp[F, S, G, GuessResultWithFeedback[R, FB], NewGameContext[G]] {
    override implicit def F: Monad[F] = baseApp.F

    override val gameSettings: GameSettings[F, S] = baseApp.gameSettings

    override val gameContextBuilder: GameContextBuilder[F, S, NewGameContext[G]] = baseApp.gameContextBuilder

    override val gamePlayBuilder: GamePlayBuilder[F, NewGameContext[G], G, GuessResultWithFeedback[R, FB]] = {
      val feedbackProviderBuilder = (answer: G) => {
        GuessFeedbackGenerator.make[F, G, FB](answer, guessAnalyzer)
      }

      engine.service.feedback.GamePlayBuilder.newMake[F, G, R, FB](baseApp.gamePlayBuilder, feedbackProviderBuilder)
    }

//    import baseApp.guessParser

    override def terminal: GameTerminal[F, G, GuessResultWithFeedback[R, FB]] = new GameTerminal[F, G, GuessResultWithFeedback[R, FB]] {
      override def getNextGuess: F[G] = baseApp.terminal.getNextGuess
      override def showGuessResult(guessResult: GuessResultWithFeedback[R, FB]): F[Unit] =
        Console[F].println(guessResult.show)
    }

    override implicit val gameStatus: GameStatus[GuessResultWithFeedback[R, FB]] = new GameStatus[GuessResultWithFeedback[R, FB]] {
      override def gameIsFinished(guessResult: GuessResultWithFeedback[R, FB]): Boolean =
        baseApp.gameStatus.gameIsFinished(guessResult.guessResult)
    }
  }

  import game.number.standalone.app.config.GameShowInstances._
  val numberGuessGameWithFeedbackApp: GuessGameApp[MyF[Int, *], GuessNumberGameSettings, Int, GuessResultWithFeedback[domain.GuessResult[Int], GuessNumberGameFeedback]] =
    new GenericGuessGameWithFeedbackApp(numberGuessGameApp, NumberGameGuessAnalyzer.make)
}
