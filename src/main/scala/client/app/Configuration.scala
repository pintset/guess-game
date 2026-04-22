package client.app

import cats.{Applicative, Monad, Show}
import cats.effect._
import cats.data.{ReaderT, StateT}
import cats.implicits.toShow
import cats.mtl.{Ask, Stateful, Tell}
import client.app.Syntax.StatefulOps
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

  // Migrate answer to some internal ReaderT
  case class AppState(gameSettings: Settings, gamesState: GamesState[Guess], feedback: Feedback, answer: Guess)
  object AppState {
    // TODO Lower does not look good in here. Techinically, for concurrent impl, it should be gameid -> Feedback)
    // answer тоже должен в конечном счёте принадлежать стейту
    val empty = AppState(GameSettings.default, GamesState[Guess](Map.empty), GuessFeedback.Lower, 0)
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
  val liftedSecretGenerator: GameSecretGenerator[MyComposedF, Guess] = new GameSecretGenerator[MyComposedF, Guess] {
    override def generateSecret(): MyComposedF[Guess] =
      StateT.inspectF { appState =>
        secretGenerator.generateSecret().run(appState.gameSettings)
      }
  }

//
//  implicit val gameServiceStateful: Stateful[MyComposedF, GamesState[Guess]] =
//    new Stateful[MyComposedF, GamesState[Guess]] {
//    override def monad: Monad[MyComposedF] = Monad[MyComposedF]
//
//    override def get: MyComposedF[GamesState[Guess]] =
//      StateT.inspect { appState => appState.gamesState }
//
//    override def set(s: GamesState[Guess]): MyComposedF[Unit] =
//      StateT.modify { appState => appState.copy(gamesState = s) }
//  }

  // Фиксированные типы тут в apply
  val guessAnalyzer: GuessAnalyzer[Guess, Feedback] = GuessAnalyzer.apply

  implicit val feedBackStateful: Stateful[MyComposedF, Feedback] = Stateful[MyComposedF, AppState].zoom(_.feedback) { (appState, feedback) =>
    appState.copy(feedback = feedback)
  }

  val answerStateful: Stateful[MyComposedF, Guess] = Stateful[MyComposedF, AppState].zoom(_.answer) { (appState, answer) =>
    appState.copy(answer = answer)
  }

  implicit val answerAsk: Ask[MyComposedF, Guess] = answerStateful.toAsk
  val guessFeedbackProvider: GuessFeedbackProvider[MyComposedF, Guess] = GuessFeedbackProvider.apply[MyComposedF, Guess, Feedback](guessAnalyzer)

  implicit val answerTell: Tell[MyComposedF, Guess] = answerStateful.toTell
  implicit val gamesStateful: Stateful[MyComposedF, GamesState[Guess]] = Stateful[MyComposedF, AppState].zoom(_.gamesState) { (appState, gamesState) =>
    appState.copy(gamesState = gamesState)
  }

  val liveEnv: Environment = new Services[MyComposedF, Guess] {
    override type Settings = GameSettings

    override def gameSettingsProvider: GameSettingsProvider[MyComposedF, Settings] =
      new LiveGameSettingsProvider

    override def gameService: GameService[MyComposedF, GameSettings, Guess] =
      new LiveGameService[MyComposedF, Settings, Guess](liftedSecretGenerator, guessFeedbackProvider)

    override def terminal: GameTerminal[MyComposedF, Guess, domain.GuessResult[Guess]] = new GameTerminal[MyComposedF, Guess, domain.GuessResult[Guess]] {
      override def getNextGuess: MyComposedF[Guess] =
        StateT.liftF {
          IO.print("Enter your next guess: ") >>
            IO.readLine.map(_.toInt)
        }

      override def showGuessResult(guessResult: domain.GuessResult[Guess]): MyComposedF[Unit] =
        StateT.inspectF { appState =>
          implicit val s: Show[domain.GuessResult[Configuration.Guess]] = GameShowInstances.guessResultShow(appState.feedback)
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