package client.app

import cats.{Applicative, Monad, Show}
import cats.effect._
import cats.data.{IndexedStateT, ReaderT, StateT}
import cats.implicits.toShow
import cats.mtl.{Ask, Stateful, Tell}
import client.app.Syntax.StatefulOps
import client.app.config.GameShowInstances
import client.model.domain
import client.model.domain.{GameId, GameSettings, GuessFeedback, GuessResult}
import client.service.GameSession.GamesState
import client.{app, service}
import client.service.{GamePlayService, GamePlayServiceFactory, GamePlayState, GameSecretGenerator, GameService, GameServiceWithFeedback, GameSession, GameSettingsProvider, GameTerminal, GameTerminalWithFeedback, GuessAnalyzer, GuessFeedbackProvider, LiveGameService, LiveGameSettingsProvider, NumberSecretGenerator, ServerGamePlayState}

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
  type GResult[X] = GuessResult[X]
  type Feedback = GuessFeedback

  // Migrate answer to some internal ReaderT
  // S – это предок GamePlayState[Guess]
  case class AppState[S <: GamePlayState[Guess]](gameSettings: Settings, gamesState: GamesState[S], feedback: Feedback, answer: Guess)
  object AppState {
    // TODO Lower does not look good in here. Techinically, for concurrent impl, it should be gameid -> Feedback)
    // answer тоже должен в конечном счёте принадлежать стейту
    def empty[S <: GamePlayState[Guess]] = AppState(GameSettings.default, GamesState[S](Map.empty), GuessFeedback.Lower, 0)
  }

  // Пришлось добавить сеттинги в стейт
  // Нужно будет подумать, можно ли это обойти как-то.
  type MyComposedF[A] = StateT[IO, AppState[ServerGamePlayState[Guess]], A]

  // F могут быть разные. Не обязательно одно и то же
  // Хотя нет — в данном случае одно и то же, потому что сервисы у меня
  // зависят от одно и того же F. Т.е. я все сервисы автоматически должен сейчас залифтить до
  // AppOp

  // Фиксированные типы тут в apply
  val guessAnalyzer: GuessAnalyzer[Guess, Feedback] = GuessAnalyzer.apply

  implicit val feedBackStateful: Stateful[MyComposedF, Feedback] = Stateful[MyComposedF, AppState[ServerGamePlayState[Guess]]].zoom(_.feedback) { (appState, feedback) =>
    appState.copy(feedback = feedback)
  }

  val answerStateful: Stateful[MyComposedF, Guess] = Stateful[MyComposedF, AppState[ServerGamePlayState[Guess]]].zoom(_.answer) { (appState, answer) =>
    appState.copy(answer = answer)
  }

  implicit val answerAsk: Ask[MyComposedF, Guess] = answerStateful.toAsk
  val guessFeedbackProvider: GuessFeedbackProvider[MyComposedF, Guess] = GuessFeedbackProvider.apply[MyComposedF, Guess, Feedback](guessAnalyzer)

  implicit val answerTell: Tell[MyComposedF, Guess] = answerStateful.toTell

  // TODO Два одинаковых имплисита. Один из приведением ниже
  implicit val gamesStateful: Stateful[MyComposedF, GamesState[ServerGamePlayState[Guess]]] = Stateful[MyComposedF, AppState[ServerGamePlayState[Guess]]].zoom(_.gamesState) { (appState, gamesState) =>
    appState.copy(gamesState = gamesState)
  }

//  implicit val gamesStateful2: Stateful[MyComposedF, GamesState[GamePlayState[Guess]]] = Stateful[MyComposedF, AppState[ServerGamePlayState[Guess]]].zoom { appState =>
//    GamesState(appState.gamesState.games.map { case (k, v) => (k, v: GamePlayState[Guess] ) })
//  } { (appState, gamesState) => appState.copy(gamesState = gamesState.asInstanceOf[GamesState[ServerGamePlayState[Guess]]]) }

  implicit val gamesStateful2: Stateful[MyComposedF, GamesState[GamePlayState[Guess]]] = Stateful[MyComposedF, AppState[ServerGamePlayState[Guess]]].zoom { appState =>
    appState.gamesState: GamesState[GamePlayState[Guess]] } { (appState, gamesState) =>
    appState.copy(gamesState = gamesState.asInstanceOf[GamesState[ServerGamePlayState[Guess]]]) }

  //  implicit val gamesStateful2: Stateful[MyComposedF, GamesState[GamePlayState[Guess]]] = new Stateful[MyComposedF, GamesState[GamePlayState[Guess]]] {
//    override def monad: Monad[MyComposedF] = implicitly
//
//    override def get: MyComposedF[GamesState[GamePlayState[Guess]]] =
//      StateT.get[IO, AppState[ServerGamePlayState[Guess]]].map { appState => GamesState(appState.gamesState.games.map { case (k, v) => (k, v: GamePlayState[Guess] ) }) }
//
//    override def set(s: GamesState[GamePlayState[Guess]]): MyComposedF[Unit] =
//      StateT.modify { appState => appState.copy(gamesState = s.asInstanceOf[GamesState[ServerGamePlayState[Guess]]])}
//  }

  val liveEnv: Environment = new Services[MyComposedF, Guess] {
    override type Settings = GameSettings

    override val gameSettingsProvider: GameSettingsProvider[MyComposedF, Settings] =
      new LiveGameSettingsProvider

    override val gameService: GameService[MyComposedF, GameSettings, Guess] = {
      val secretGenerator: GameSecretGenerator[MyComposedF, Guess, Settings] = NumberSecretGenerator.make
      val gameSession = GameSession.make(secretGenerator, ServerGamePlayState.initial[Guess])
      val gamePlayServiceFactory: GameId => GamePlayService[MyComposedF, Guess] = gameId => GamePlayServiceFactory.makeServer[MyComposedF, Guess](gameId)

      val coreGameService = new LiveGameService[MyComposedF, Settings, Guess](gameSession, gamePlayServiceFactory)
      GameServiceWithFeedback.make(coreGameService, guessFeedbackProvider)
    }

    override val terminal: GameTerminal[MyComposedF, Guess, GResult] = {
      import GameShowInstances._

      implicit val feedbackAsk: Ask[MyComposedF, Feedback] = feedBackStateful.toAsk

      val gameTerminal = GameTerminal[MyComposedF, Guess, GResult](_.toInt)
      GameTerminalWithFeedback[MyComposedF, Guess, GResult, Feedback](gameTerminal)
    }
  }

  implicit val environmentAsk: Ask[MyComposedF, Environment] = Ask.const[MyComposedF, Environment](liveEnv)

  type Environment = Services[MyComposedF, Guess]

  // type Environment = GameService[GameServiceOp, GameSettings] with GameSettingsProvider[IO, GameSettings] with GameShowInstances with GameSettingsInstances

  // type MyComposedF[A] = StateT[IO, AppState, A]

  type AppOp[A] = ReaderT[MyComposedF, Environment, A]

  // val liveEnv = new LiveGameService with LiveGameSettingsProvider with LiveGameShowInstances with LiveGameSettingsInstances

  def readEnv: AppOp[Environment] = ReaderT.ask
}