package game.number.distributed.client

import cats._
import cats.implicits._
import cats.effect.Sync
import cats.effect.std.Console
import engine.core.{GuessGameWithContextApp, domain}
import engine.core.domain.GameId
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core
import engine.service.core.{GameContextBuilder, GamePlay, GamePlayBuilder, GameSettings, GuessParser}
import game.number.standalone.app.config.GameShowInstances
import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
import game.number.standalone.service.NumberGameSettings

case class GameContext(gameId: GameId)

object GameContextBuilder {
  def make[F[_]: Functor](client: GuessGameHttpApiClient[F, Int, GuessResultWithFeedback[domain.GuessResult[Int], GuessNumberGameFeedback]]): GameContextBuilder[F, GuessNumberGameSettings, GameContext] = new GameContextBuilder[F, GuessNumberGameSettings, GameContext] {
    def buildContext(gameSettings: GuessNumberGameSettings): F[GameContext] =
      client.startGame(gameSettings).map(GameContext)
  }
}

object GamePlay {
  // TODO Запихнуть GameId как-нибудь в клиента?
  def make[F[_]](gameId: GameId, client: GuessGameHttpApiClient[F, Int, GuessResultWithFeedback[domain.GuessResult[Int], GuessNumberGameFeedback]]) = new GamePlay[F, Int, GuessResultWithFeedback[domain.GuessResult[Int], GuessNumberGameFeedback]] {
    override def makeGuess(guess: Int): F[GuessResultWithFeedback[domain.GuessResult[Int], GuessNumberGameFeedback]] =
      client.guess(gameId, guess)
  }
}

object GamePlayBuilder {
  def make[F[_]: Applicative](client: GuessGameHttpApiClient[F, Int, GuessResultWithFeedback[domain.GuessResult[Int], GuessNumberGameFeedback]]) = new GamePlayBuilder[F, GameContext, Int, GuessResultWithFeedback[domain.GuessResult[Int], GuessNumberGameFeedback]] {
    override def buildGamePlay(gameContext: GameContext): F[GamePlay[F, Int, GuessResultWithFeedback[domain.GuessResult[Int], GuessNumberGameFeedback]]] =
      GamePlay.make(gameContext.gameId, client).pure[F]
  }
}

object GameApp {
  class HttpClientGuessGameWithFeedbackApp[F[_]: Sync: Console](client: GuessGameHttpApiClient[F, Int, GuessResultWithFeedback[domain.GuessResult[Int], GuessNumberGameFeedback]]) extends GuessGameWithContextApp[F] {
    override implicit def F: Monad[F] = implicitly

    override type Settings = GuessNumberGameSettings
    override type Guess = Int
    override type GuessResult = GuessResultWithFeedback[domain.GuessResult[Int], GuessNumberGameFeedback]
    override type Context = GameContext

    override val gameSettings: GameSettings[F, Settings] =
      NumberGameSettings.make

    override val gameContextBuilder: GameContextBuilder[F, Settings, Context] =
      GameContextBuilder.make(client)

    override val gamePlayBuilder: GamePlayBuilder[F, Context, Guess, GuessResult] =
      GamePlayBuilder.make(client)

    implicit val guessParser: GuessParser[Guess] = _.toInt

    override val terminal: core.GameTerminal[F, Guess, GuessResult] = {
      import GameShowInstances._
      core.GameTerminal.make[F, Guess, GuessResult]
    }

    override implicit val gameStatus: core.GameStatus[GuessResult] = new core.GameStatus[GuessResult] {
      override def gameIsFinished(guessResult: GuessResult): Boolean =
        guessResult.guessResult.gameIsFinished
    }
  }
}