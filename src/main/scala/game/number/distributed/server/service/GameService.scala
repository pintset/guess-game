package game.number.distributed.server.service

import cats._
import cats.implicits._
import cats.effect._
import cats.effect.implicits._
import cats.effect.std.Queue
import cats.mtl.Stateful
import engine.core.{GuessGameApp, GuessGameWithContextApp, domain}
import engine.core.domain.GameId
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core
import engine.service.core.GamePlay.GamePlayState
import engine.service.core.{GameContext, GameContextBuilder, GamePlayBuilder, GameSettings, GameStatus, GameTerminal, NewGameContext}
import engine.service.core.GameSession.GameSessionState
import engine.service.feedback.GuessFeedbackGenerator
import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
import game.number.standalone.service.{NumberGameGuessAnalyzer, NumberGameSecretGenerator}

object StatefulRef {
  def of[F[_]: Ref.Make: Monad, A](initialState: A): F[Stateful[F, A]] = Ref.of[F, A](initialState).map { ref =>
    new Stateful[F, A] {
      def monad: Monad[F] = implicitly
      def get: F[A] = ref.get
      def set(s: A): F[Unit] = ref.set(s)
    }
  }
}

// Эта штука должна отрабатывать на старт гейм. Можно добавить в терминал, для автоматикки?
//object GameContextBuilder {
//  def make[F[_]]
//}

// Эта штука должна уметь создавать игры внутри стейта по запросу. Она их создаёт и умеет возвращать.
// У неё нужно будет вызывать build ... и передавать контесст
object GamePlayBuilder {
  def make[F[_]: Sync, Guess: Eq]: F[GamePlayBuilder[F, GameContext[Guess], Guess, domain.GuessResult[Guess]]] = {
    StatefulRef.of[F, GameSessionState[GamePlayState[Guess]]](GameSessionState.empty).map { implicit stateful =>
      engine.service.core.GamePlayBuilder.make[F, Guess]
    }
  }
}

object GameTerminal {
  def make[F[_], Guess, GuessResult](guessQueue: Queue[F, Guess], guessResultQueue: Queue[F, GuessResult]): GameTerminal[F, Guess, GuessResult] = new GameTerminal[F, Guess, GuessResult] {
    override def getNextGuess: F[Guess] =
      guessQueue.take

    // TODO Тут ещё можно через эффект (через State) замутить
    // Тут у меня сервер шлёт респонз по сути. Попробовать это прооптимизировать без очереди
    override def showGuessResult(guessResult: GuessResult): F[Unit] =
      guessResultQueue.offer(guessResult)
  }
}

object GameSettings {
  def make[F[_]: Applicative](settings: GuessNumberGameSettings): GameSettings[F, GuessNumberGameSettings] = new GameSettings[F, GuessNumberGameSettings] {
    override def getSettings: F[GuessNumberGameSettings] = settings.pure[F]
  }
}

// TODO По хорошему нужно сделать так, чтобы когда игра завершалась, её инстанс удалялся
// Либо нужен вообще один инстанс, и удаляться должны стейты. Стейт — это пара очередей + стейт последнего хода
// Стейт пока сам хранить не будем, только очереди

// StatefulRef.of[F, GamePlayState[Int]](GamePlayState.initial[Int]).map { implicit stateful =>

object GameApp {
  type MyGuessGameWithContextApp[F[_]] = GuessGameWithContextApp[F] {type Settings = GuessNumberGameSettings; type Guess = Int; type GuessResult = domain.GuessResult[Int]; type Context = NewGameContext[Int]}

  class HttpServerGuessGameApp[F[_]: Sync: Stateful[*[_], GamePlayState[Int]]](settings: GuessNumberGameSettings, guessQueue: Queue[F, Int], guessResultQueue: Queue[F, domain.GuessResult[Int]]) extends GuessGameWithContextApp[F] {
    override implicit def F: Monad[F] = implicitly

    override type Settings = GuessNumberGameSettings
    override type Guess = Int
    override type GuessResult = domain.GuessResult[Guess]
    override type Context = NewGameContext[Guess]

    override def gameSettings: GameSettings[F, Settings] =
      GameSettings.make(settings)

    override def gameContextBuilder: GameContextBuilder[F, Settings, Context] = {
      val secretGenerator = NumberGameSecretGenerator.make
      GameContextBuilder.newMake(secretGenerator)
    }

    override def gamePlayBuilder: GamePlayBuilder[F, Context, Guess, GuessResult] =
      engine.service.core.GamePlayBuilder.newMake[F, Guess]

    override def terminal: core.GameTerminal[F, Guess, GuessResult] =
      GameTerminal.make(guessQueue, guessResultQueue)

    override implicit val gameStatus: core.GameStatus[GuessResult] = new core.GameStatus[GuessResult] {
      override def gameIsFinished(guessResult: GuessResult): Boolean =
        guessResult.gameIsFinished
    }
  }

  class HttpServerGuessGameAppWithFeedback[F[_]](val baseApp: HttpServerGuessGameApp[F])(guessQueue: Queue[F, Int], guessResultQueue: Queue[F, GuessResultWithFeedback[domain.GuessResult[Int], GuessNumberGameFeedback]]) extends GuessGameWithContextApp[F] {
    override implicit def F: Monad[F] = baseApp.F

    override type Settings = baseApp.Settings
    override type Guess = baseApp.Guess
    override type GuessResult = GuessResultWithFeedback[baseApp.GuessResult, GuessNumberGameFeedback]
    override type Context = baseApp.Context

    override def gameSettings: GameSettings[F, Settings] = baseApp.gameSettings

    override def gameContextBuilder: GameContextBuilder[F, Settings, Context] = baseApp.gameContextBuilder

    override def gamePlayBuilder: GamePlayBuilder[F, Context, Guess, GuessResultWithFeedback[baseApp.GuessResult, GuessNumberGameFeedback]] = {
      val feedbackProviderBuilder = (answer: Guess) => {
        GuessFeedbackGenerator.make[F, Guess, GuessNumberGameFeedback](answer, NumberGameGuessAnalyzer.make)
      }

      engine.service.feedback.GamePlayBuilder.newMake[F, Guess, baseApp.GuessResult, GuessNumberGameFeedback](baseApp.gamePlayBuilder, feedbackProviderBuilder)
    }

    override def terminal: core.GameTerminal[F, Guess, GuessResult] =
      GameTerminal.make[F, Guess, GuessResult](guessQueue, guessResultQueue)

    override implicit val gameStatus: GameStatus[GuessResult] = new GameStatus[GuessResult] {
      override def gameIsFinished(guessResult: GuessResult): Boolean =
        baseApp.gameStatus.gameIsFinished(guessResult.guessResult)
    }
  }
}