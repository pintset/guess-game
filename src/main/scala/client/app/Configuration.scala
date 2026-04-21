package client.app

import cats.{Applicative, Monad, Show}
import cats.effect._
import cats.data.{ReaderT, StateT}
import cats.implicits.toShow
import cats.mtl.{Ask, Stateful}
import client.app.config.GameShowInstances
import client.model.domain
import client.model.domain.{GameSettings, GuessFeedback}
import client.{app, service}
import client.service.GameSecretGenerator.GameSecretGeneratorOp
import client.service.{GameSecretGenerator, GameService, GameSettingsProvider, GameTerminal, GuessAnalyzer, GuessFeedbackProvider, LiveGameSecretGenerator, LiveGameService, LiveGameSettingsProvider}
import client.service.GameService.{GameServiceOp, GamesState}

//object Configuration {
//  type Environment = GameService[GameServiceOp, GameSettings] with GameSettingsProvider[IO, GameSettings] with GameShowInstances with GameSettingsInstances
//
//  // type MyComposedF[A] = StateT[IO, AppState, A]
//
//  type MyComposedF[A] = StateT[IO, GamesState, A]
//
//  type AppOp[A] = ReaderT[MyComposedF, Environment, A]
//
//  val liveEnv = new LiveGameService with LiveGameSettingsProvider with LiveGameShowInstances with LiveGameSettingsInstances
//
//  def readEnv: AppOp[Environment] = ReaderT.ask
//}

// Env Reader => GamesState StateT

// -------------------------------

object Configuration {
  type Guess = Int
  type Settings = GameSettings
  type Feedback = GuessFeedback

  case class AppState(gameSettings: Settings, gamesState: GamesState[Guess], guessFeedback: Feedback)
  object AppState {
    // TODO Lower does not look good in here
    val empty = AppState(GameSettings.default, GamesState[Guess](Map.empty), GuessFeedback.Lower)
  }

  // Пришлось добавить сеттинги в стейт
  // Нужно будет подумать, можно ли это обойти как-то.
  type MyComposedF[A] = StateT[IO, AppState, A]

  // F могут быть разные. Не обязательно одно и то же
  // Хотя нет — в данном случае одно и то же, потому что сервисы у меня
  // зависят от одно и того же F. Т.е. я все сервисы автоматически должен сейчас залифтить до
  // AppOp
  type SecretGeneratorF[A] = ReaderT[IO, GameSettings, A]
  val secretGenerator: LiveGameSecretGenerator[SecretGeneratorF] = new LiveGameSecretGenerator
  implicit val liftedSecretGenerator: GameSecretGenerator[MyComposedF, Guess] = new GameSecretGenerator[MyComposedF, Guess] {
    override def generateSecret(): MyComposedF[Guess] =
      StateT.inspectF { appState =>
        secretGenerator.generateSecret().run(appState.gameSettings)
      }
  }

  implicit val gameServiceStateful: Stateful[MyComposedF, GamesState[Guess]] = new Stateful[MyComposedF, GamesState[Guess]] {
    override def monad: Monad[MyComposedF] = Monad[MyComposedF]

    override def get: MyComposedF[GamesState[Guess]] =
      StateT.inspect { appState => appState.gamesState }

    override def set(s: GamesState[Guess]): MyComposedF[Unit] =
      StateT.modify { appState => appState.copy(gamesState = s) }
  }

  implicit val feedbackProviderStateful: Stateful[MyComposedF, Feedback] = new Stateful[MyComposedF, Feedback] {
    override def monad: Monad[MyComposedF] = Monad[MyComposedF]

    override def get: MyComposedF[Feedback] =
      StateT.inspect { appState => appState.guessFeedback }

    override def set(s: Feedback): MyComposedF[Unit] =
      StateT.modify { appState => appState.copy(guessFeedback = s) }
  }

  // Фиксированные типы тут в apply
  implicit val guessAnalyzer: GuessAnalyzer[Guess, Feedback] = GuessAnalyzer.apply

  implicit val guessFeedbackProvider: GuessFeedbackProvider[MyComposedF, Guess, Feedback] = GuessFeedbackProvider.apply[MyComposedF, Guess, Feedback]

//  val liveEnv: Environment = new Services[MyComposedF, Guess] {
//    type Settings = GameSettings
//
//    override def gameSettingsProvider: GameSettingsProvider[MyComposedF, Settings] =
//      new LiveGameSettingsProvider
//
//    override def gameService: GameService[MyComposedF, Settings, Guess] =
//      new LiveGameService[MyComposedF, Settings, Guess, Feedback]
//
//    override def gameTerminal: service.GameTerminal[MyComposedF, Guess, domain.GuessResult[Guess]] = new GameTerminal[MyComposedF, Guess, domain.GuessResult[Guess]] {
//      override def getNextGuess: MyComposedF[Guess] =
//        StateT.liftF {
//          IO.print("Enter your next guess: ") >>
//            IO.readLine.map(_.toInt)
//        }
//
//      override def showGuessResult(guessResult: domain.GuessResult[Guess]): MyComposedF[Unit] =
//        StateT.inspectF { appState =>
//          implicit val s: Show[domain.GuessResult[Configuration.Guess]] = GameShowInstances.guessResultShow(appState.guessFeedback)
//          IO.println(guessResult.show)
//        }
//    }
//  }

  val liveEnv: Environment = new Services[MyComposedF, Guess] {
    override type Settings = GameSettings

    override def gameSettingsProvider: GameSettingsProvider[MyComposedF, Settings] =
      new LiveGameSettingsProvider

    override def gameService: GameService[MyComposedF, GameSettings, Guess] =
      new LiveGameService[MyComposedF, Settings, Guess, Feedback]

    override def gameTerminal: GameTerminal[MyComposedF, Guess, domain.GuessResult[Guess]] = new GameTerminal[MyComposedF, Guess, domain.GuessResult[Guess]] {
      override def getNextGuess: MyComposedF[Guess] =
        StateT.liftF {
          IO.print("Enter your next guess: ") >>
            IO.readLine.map(_.toInt)
        }

      override def showGuessResult(guessResult: domain.GuessResult[Guess]): MyComposedF[Unit] =
        StateT.inspectF { appState =>
          implicit val s: Show[domain.GuessResult[Configuration.Guess]] = GameShowInstances.guessResultShow(appState.guessFeedback)
          IO.println(guessResult.show)
        }
    }
  }

  implicit val environmentAsk: Ask[MyComposedF, Environment] = new Ask[MyComposedF, Environment] {
    override def applicative: Applicative[MyComposedF] = Applicative[MyComposedF]

    override def ask[E2 >: Environment]: MyComposedF[E2] = StateT.pure(liveEnv)
  }

  type Environment = Services[MyComposedF, Guess]

  // type Environment = GameService[GameServiceOp, GameSettings] with GameSettingsProvider[IO, GameSettings] with GameShowInstances with GameSettingsInstances

  // type MyComposedF[A] = StateT[IO, AppState, A]



  type AppOp[A] = ReaderT[MyComposedF, Environment, A]

  // val liveEnv = new LiveGameService with LiveGameSettingsProvider with LiveGameShowInstances with LiveGameSettingsInstances

  def readEnv: AppOp[Environment] = ReaderT.ask
}