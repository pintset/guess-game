package game.number.distributed.server.service

import cats._
import cats.implicits._
import cats.effect._
import cats.effect.implicits._
import cats.effect.std.{Console, Queue}
import cats.mtl.{Ask, Stateful}
import engine.core.{GameEngine, GuessGameApp}
import engine.service.core.{GameSettings, GameTerminal}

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
//object GamePlayBuilder {
//  def make[F[_]: Sync, Guess: Eq]: F[GamePlayBuilder[F, Guess, domain.GuessResult[Guess], GameContext[Guess]]] = {
//    StatefulRef.of[F, GameSessionState[GamePlayState[Guess]]](GameSessionState.empty).map { implicit stateful =>
//      engine.service.core.GamePlayBuilder.make[F, Guess]
//    }
//  }
//}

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
  def make[F[_]: Applicative, S](settings: S): GameSettings[F, S] = new GameSettings[F, S] {
    override def getSettings: F[S] = settings.pure[F]
  }
}

// TODO По хорошему нужно сделать так, чтобы когда игра завершалась, её инстанс удалялся
// Либо нужен вообще один инстанс, и удаляться должны стейты. Стейт — это пара очередей + стейт последнего хода
// Стейт пока сам хранить не будем, только очереди

// StatefulRef.of[F, GamePlayState[Int]](GamePlayState.initial[Int]).map { implicit stateful =>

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

object HttpServerGameApp {
  def make[F[_]: Applicative, S, G, R](
    settings: S,
    gameEngine: GameEngine[F, S, G, R],
    guessQueue: Queue[F, G],
    guessResultQueue: Queue[F, R]) = new GuessGameApp[F] {

    type Settings = S
    type Guess = G
    type GuessResult = R

    val gameSettings: GameSettings[F, Settings] =
      GameSettings.make(settings)

    val engine: GameEngine[F, Settings, Guess, GuessResult] = gameEngine

    val terminal: GameTerminal[F, Guess, GuessResult] =
      GameTerminal.make(guessQueue, guessResultQueue)
  }
}

object HttpServerGameAppOld {
//  def make[F[_]: Stateful[*[_], GamePlayState[G]]: Sync, S, G: Eq](
//    settings: S,
//    secretGenerator: GameSecretGenerator[F, S, G],
//    guessQueue: Queue[F, G],
//    guessResultQueue: Queue[F, domain.GuessResult[G]]
//  ): GenericGuessGameAppWithSpecificContext[F] { type Guess = G; type GuessResult = domain.GuessResult[Guess] } = new GenericGuessGameAppWithSpecificContext[F] {
//
//    // Дубликат со Standalone (все типы)
//    type Settings = S
//    type Guess = G
//    type GuessResult = domain.GuessResult[Guess]
//
//    // Дубликат со Standalone
//    implicit def F: Monad[F] = implicitly
//
//    val gameSettings: GameSettings[F, Settings] =
//      GameSettings.make(settings)
//
//    // Дубликат со Standalone
//    val gameContextBuilder: GameContextBuilder[F, Settings, Context] =
//      GameContextBuilder.make(secretGenerator)
//
//    // Дубликат со Standalone
//    val gamePlayBuilder: GamePlayBuilder[F, Guess, GuessResult, Context] =
//      core.GamePlayBuilder.make
//
//    val terminal: core.GameTerminal[F, Guess, GuessResult] =
//      GameTerminal.make(guessQueue, guessResultQueue)
//
//    // Дубликат со Standalone
//    implicit val gameStatus: GameStatus[GuessResult] = new GameStatus[GuessResult] {
//      override def gameIsFinished(guessResult: GuessResult): Boolean =
//        guessResult.gameIsFinished
//    }
//  }

//  object GenericGuessGameWithFeedbackApp {
//    // TODO .withFeedback
//    // Change Sync to concurrent for terminal
//    def make[F[_]: Stateful[*[_], GamePlayState[baseApp.Guess]]: Sync, FB](baseApp: GenericGuessGameAppWithSpecificContext[F])(
//      guessAnalyzer: GuessAnalyzer[baseApp.Guess, FB],
//      feedbackResultQueue: Queue[F, FB]): GenericGuessGameAppWithSpecificContext[F] = new GenericGuessGameAppWithSpecificContext[F] {
//      type Settings = baseApp.Settings
//      type Guess = baseApp.Guess
//      type GuessResult = GuessResultWithFeedback[baseApp.GuessResult, FB]
//
//      implicit val F: Monad[F] = implicitly
//
//      val gameSettings: GameSettings[F, Settings] = baseApp.gameSettings
//
//      val gameContextBuilder: GameContextBuilder[F, Settings, Context] = baseApp.gameContextBuilder
//
//      val gamePlayBuilder: GamePlayBuilder[F, Guess, GuessResult, Context] = {
//        implicit val gamePlayState: Ask[F, GamePlayState[baseApp.Guess]] = Stateful[F, GamePlayState[baseApp.Guess]].toAsk
//        engine.service.feedback.GamePlayBuilder.make[F, Guess, baseApp.GuessResult, FB](baseApp.gamePlayBuilder, guessAnalyzer)
//      }
//
//      // Не совпадает только terminal со standalonе версией
//      val terminal: core.GameTerminal[F, Guess, GuessResult] = new core.GameTerminal[F, Guess, GuessResult] {
//        override def getNextGuess: F[Guess] = baseApp.terminal.getNextGuess
//
//        override def showGuessResult(guessResult: GuessResult): F[Unit] =
//          baseApp.terminal.showGuessResult(guessResult.guessResult) *>
//            feedbackResultQueue.offer(guessResult.feedback)
//      }
//
//      implicit val gameStatus: GameStatus[GuessResult] = new GameStatus[GuessResult] {
//        override def gameIsFinished(guessResult: GuessResult): Boolean =
//          baseApp.gameStatus.gameIsFinished(guessResult.guessResult)
//      }
//    }
//  }
}