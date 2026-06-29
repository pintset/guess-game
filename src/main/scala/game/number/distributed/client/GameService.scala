package game.number.distributed.client

import cats._
import cats.effect.implicits.genConcurrentOps_
import cats.implicits._
import cats.effect.{Concurrent, Sync}
import cats.effect.std.Console
import engine.core.{GameEngine, GameEngineWithContext, GuessGameApp, domain}
import engine.core.domain.GameId
import engine.core.syntax.GuessResultOps
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core
import engine.service.core.{GameContextBuilder, GamePlay, GamePlayBuilder, GameSettings, GuessParser}
import game.number.standalone.app.config.GameShowInstances
import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
import game.number.standalone.service.NumberGameSettings

case class GameContext(gameId: GameId)

object GamePlay {
  // TODO Запихнуть GameId как-нибудь в клиента?
  def make[F[_], S, G, R](gameId: GameId, client: GuessGameRemoteClient[F, S, G, R]) = new GamePlay[F, G, R] {
    def makeGuess(guess: G): F[R] =
      client.guess(gameId, guess)
  }
}

object GamePlayBuilder {
  def make[F[_]: Applicative, S, G, R](client: GuessGameRemoteClient[F, S, G, R]) = new GamePlayBuilder[F, G, R, GameContext] {
    def buildGamePlay(gameContext: GameContext): F[GamePlay[F, G, R]] =
      GamePlay.make(gameContext.gameId, client).pure[F]
  }
}

//object ConsoleGuessGameApp {
//  def make[F[_]: Console: FlatMap, S, G, R: Show](
//    settings: GameSettings[F, S],
//    m: GameEngine[F, S, G, R],
//    guessParser: GuessParser[G]
//  ) = new GuessGameApp[F] {
//    type Settings = S
//    type Guess = G
//    type GuessResult = R
//
//    val gameSettings: GameSettings[F, Settings] = settings
//    val engine: GameEngine[F, Settings, Guess, GuessResult] = m
//
//    val terminal: GameTerminal[F, Guess, GuessResult] =
//      GameTerminal.make(guessParser)
//  }
//}

//object HttpServerGameApp {
//  def make[F[_]: Applicative, S, G, R](
//    settings: S,
//    gameEngine: GameEngine[F, S, G, R],
//    guessQueue: Queue[F, G],
//    guessResultQueue: Queue[F, R]) = new GuessGameApp[F] {
//
//    type Settings = S
//    type Guess = G
//    type GuessResult = R
//
//    val gameSettings: GameSettings[F, Settings] =
//      GameSettings.make(settings)
//
//    val engine: GameEngine[F, Settings, Guess, GuessResult] = gameEngine
//
//    val terminal: GameTerminal[F, Guess, GuessResult] =
//      GameTerminal.make(guessQueue, guessResultQueue)
//  }
//}

// TODO У меня тут клиент аж у в несколько слоёв оборачивается. Я думаю их можно убрать. Один как минимум
// Либо вообще из client сделать сразу ClientGameEngine. И эта штука полностью судя по всему может быть generic относительно Result
// Если исключить gameStatus
object HttpClientGameEngine {
//  def make[F[_]: Monad, S, G, FB](client: GuessGameHttpApiClient[F, S, G, GuessResultWithFeedback[domain.GuessResult[G], FB]]) = new GameEngineWithContext[F, S, G, GuessResultWithFeedback[domain.GuessResult[G], FB], GameContext] {
//    val gameContextBuilder: GameContextBuilder[F, S, GameContext] =
//      gameSettings => client.startGame(gameSettings).map(GameContext)
//
//    val gamePlayBuilder: GamePlayBuilder[F, G, GuessResultWithFeedback[domain.GuessResult[G], FB], GameContext] =
//      GamePlayBuilder.make(client)
//
//    implicit val gameStatus: core.GameStatus[GuessResultWithFeedback[domain.GuessResult[G], FB]] = new core.GameStatus[GuessResultWithFeedback[domain.GuessResult[G], FB]] {
//      override def gameIsFinished(guessResult: GuessResultWithFeedback[domain.GuessResult[G], FB]): Boolean =
//        guessResult.guessResult.gameIsFinished
//    }
//  }

  def make[F[_]: Concurrent, S, G, FB](client: GuessGameRemoteClient[F, S, G, GuessResultWithFeedback[domain.GuessResult[G], FB]]) = new GameEngine[F, S, G, GuessResultWithFeedback[domain.GuessResult[G], FB]] {
    val gameService: core.GameService[F, S, G, GuessResultWithFeedback[domain.GuessResult[G], FB]] = gameSettings =>
      client
        .startGame(gameSettings)
        .memoize
        .map { gameIdF =>
          guess => gameIdF >>= { gameId => client.guess(gameId, guess) }
        }

    // TODO Вот тут есть duplication. А GameService выше можно к примеру в make вынести отдельный. Нужно подумать.
    implicit val gameStatus: core.GameStatus[GuessResultWithFeedback[domain.GuessResult[G], FB]] = new core.GameStatus[GuessResultWithFeedback[domain.GuessResult[G], FB]] {
      override def gameIsFinished(guessResult: GuessResultWithFeedback[domain.GuessResult[G], FB]): Boolean =
        guessResult.guessResult.gameIsFinished
    }
  }
}

//object GameApp {
//  class HttpClientGuessGameWithFeedbackApp[F[_]: Sync: Console](client: GuessGameHttpApiClient[F, Int, GuessResultWithFeedback[domain.GuessResult[Int], GuessNumberGameFeedback]]) extends GuessGameWithContextApp[F] {
//    override implicit def F: Monad[F] = implicitly
//
//    override type Settings = GuessNumberGameSettings
//    override type Guess = Int
//    override type GuessResult = GuessResultWithFeedback[domain.GuessResult[Int], GuessNumberGameFeedback]
//    override type Context = GameContext
//
//    override val gameSettings: GameSettings[F, Settings] =
//      NumberGameSettings.make
//
//    override val gameContextBuilder: GameContextBuilder[F, Settings, Context] =
//      GameContextBuilder.make(client)
//
//    override val gamePlayBuilder: GamePlayBuilder[F, Context, Guess, GuessResult] =
//      GamePlayBuilder.make(client)
//
//    implicit val guessParser: GuessParser[Guess] = _.toInt
//
//    override val terminal: core.GameTerminal[F, Guess, GuessResult] = {
//      import GameShowInstances._
//      core.GameTerminal.make[F, Guess, GuessResult]
//    }
//
//    override implicit val gameStatus: core.GameStatus[GuessResult] = new core.GameStatus[GuessResult] {
//      override def gameIsFinished(guessResult: GuessResult): Boolean =
//        guessResult.guessResult.gameIsFinished
//    }
//  }
//}