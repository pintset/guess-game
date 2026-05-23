package game.number.standalone.app

import cats._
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
import game.number.standalone.app.NewConfiguration.AppState
import game.number.standalone.app.NewNewConfiguration.MyF
import game.number.standalone.model.domain.GuessNumberGameSettings
import game.number.standalone.service.{NumberGameSecretGenerator, NumberGameSettings}

object NewNewNewConfiguration {
  trait GameProtocol {
    type Settings
    type Guess
    type GuessResult
    type Context
  }

  trait GuessGameApp[F[_], P <: GameProtocol] {
    implicit def F: Monad[F]

    // Обращаемся к типам через проекцию P#
    def gameSettings: GameSettings[F, P#Settings]

    def gameService: GameService[F, P#Settings, P#Guess, P#GuessResult]

    def terminal: GameTerminal[F, P#Guess, P#GuessResult]

    implicit val gameStatus: GameStatus[P#GuessResult]

    private def play(game: GamePlay[F, P#Guess, P#GuessResult]): F[P#GuessResult] =
      terminal.getNextGuess
        .flatMap(game.makeGuess)
        .flatTap(terminal.showGuessResult)
        .iterateUntil(_.gameIsFinished)

    def run: F[P#GuessResult] =
      gameSettings.getSettings >>= gameService.createGame >>= play
  }

  trait HasContext[F[_], P <: GameProtocol] {
    implicit def F: Monad[F]

    def gameContextBuilder: GameContextBuilder[F, P#Settings, P#Context]

    def gamePlayBuilder: GamePlayBuilder[F, P#Context, P#Guess, P#GuessResult]

    val gameService: GameService[F, P#Settings, P#Guess, P#GuessResult] =
      new GameService[F, P#Settings, P#Guess, P#GuessResult] {
        override def createGame(gameSettings: P#Settings): F[GamePlay[F, P#Guess, P#GuessResult]] = {
          gameContextBuilder.buildContext(gameSettings) >>= gamePlayBuilder.buildGamePlay
        }
      }
  }

  trait GuessGameWithContextApp[F[_], P <: GameProtocol]
    extends GuessGameApp[F, P] with HasContext[F, P]

  class StandaloneGuessGameApp[
    F[_] : Stateful[*[_], AppState[G]] : Sync : Console,
    P <: GameProtocol {type Guess = G; type GuessResult = domain.GuessResult[G]; type Context = NewGameContext[G]},
    G: Eq
  ](
     parser: String => G,
     settings: GameSettings[F, P#Settings],
     secretGenerator: GameSecretGenerator[F, G, P#Settings]
   ) extends GuessGameWithContextApp[F, P] {

    override implicit def F: Monad[F] = implicitly

    override val gameSettings: GameSettings[F, P#Settings] = settings

    override val gameContextBuilder: GameContextBuilder[F, P#Settings, NewGameContext[G]] =
      GameContextBuilder.newMake[F, P#Settings, G](secretGenerator)

    override val gamePlayBuilder: GamePlayBuilder[F, NewGameContext[G], G, domain.GuessResult[G]] = {
      implicit val gamePlayState: Stateful[F, GamePlayState[G]] =
        Stateful[F, AppState[G]].zoom(_.gamePlayState)((appState, ngps) => appState.copy(gamePlayState = ngps))
      GamePlayBuilder.newMake[F, G]
    }

    implicit val guessParser: GuessParser[G] = parser(_)
    override val terminal: GameTerminal[F, G, domain.GuessResult[G]] = GameTerminal.make[F, G, domain.GuessResult[G]]

    override implicit val gameStatus: GameStatus[domain.GuessResult[G]] =
      _.gameIsFinished
  }

  class GenericGuessGameWithFeedbackApp[
    F[_] : Sync : Console,
    G,
    P <: GameProtocol {type Guess = G; type Context = NewGameContext[G]}, // Исходный протокол базовой игры
    FB
  ](
     val baseApp: GuessGameWithContextApp[F, P],
     guessAnalyzer: GuessAnalyzer[P#Guess, FB]
   )(implicit val S: Show[GuessResultWithFeedback[P#GuessResult, FB]])
    extends GuessGameWithContextApp[F, GameProtocol {
      // Объявляем НОВЫЙ протокол на лету прямо в секции extends!
      type Settings = P#Settings
      type Guess = P#Guess
      type Context = P#Context
      type GuessResult = GuessResultWithFeedback[P#GuessResult, FB] // Старый результат берется из P#
    }] {

    // Переопределяем целевой тип, чтобы компилятору было проще
    type TargetResult = GuessResultWithFeedback[P#GuessResult, FB]

    override implicit def F: Monad[F] = baseApp.F

    override val gameSettings: GameSettings[F, P#Settings] = baseApp.gameSettings
    override val gameContextBuilder: GameContextBuilder[F, P#Settings, P#Context] = baseApp.gameContextBuilder

    override val gamePlayBuilder: GamePlayBuilder[F, P#Context, P#Guess, TargetResult] = {
      val feedbackProviderBuilder = (answer: P#Guess) => GuessFeedbackGenerator.make[F, P#Guess, FB](answer, guessAnalyzer)
      engine.service.feedback.GamePlayBuilder.newMake[F, P#Guess, P#GuessResult, FB](baseApp.gamePlayBuilder, feedbackProviderBuilder)
    }

    override def terminal: GameTerminal[F, P#Guess, TargetResult] = new GameTerminal[F, P#Guess, TargetResult] {
      override def getNextGuess: F[P#Guess] = baseApp.terminal.getNextGuess

      override def showGuessResult(guessResult: TargetResult): F[Unit] = Console[F].println(guessResult.show)
    }

    override implicit val gameStatus: GameStatus[TargetResult] =
      guessResult => baseApp.gameStatus.gameIsFinished(guessResult.guessResult)
  }

  //// Стандартный протокол для игры в числа
  trait NumberGameProtocol extends GameProtocol {
    type Settings = GuessNumberGameSettings
    type Guess = Int
    type GuessResult = domain.GuessResult[Int]
    type Context = NewGameContext[Int]
  }
}

//object NewNewNewConfiguration {
//  val numberGuessGameApp: GuessGameWithContextApp[MyF[Int, *], NumberGameProtocol] =
//    new StandaloneGuessGameApp[MyF[Int, *], NumberGameProtocol,(_.toInt, NumberGameSettings.make, NumberGameSecretGenerator.make)
//}