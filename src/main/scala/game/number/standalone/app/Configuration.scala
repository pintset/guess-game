package game.number.standalone.app

import cats.{Eq, FlatMap, Monad, Show}
import cats.effect._
import cats.data.StateT
import cats.effect.std.Console
import cats.implicits.{toFunctorOps, toShow}
import cats.mtl.{Ask, Stateful}
import engine.core.domain.GuessResult
import engine.core.syntax.StatefulOps
import engine.core.{GuessGameApp, domain}
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core
import engine.service.core.GamePlay.GamePlayState
import engine.service.core.{DefaultGameContextBuilder, DefaultGamePlayBuilder, GameContext, GameContextBuilder, GamePlay, GamePlayBuilder, GameSecretGenerator, GameService, GameServiceWithContext, GameSettings, GameStatus, GameTerminal, GuessParser}
import engine.service.core.GameSession.GameSessionState
import engine.service.feedback.GuessAnalyzer
import game.number.standalone.app.Configuration.DefaultGuessGameWithFeedbackService
import game.number.standalone.app.config.GameShowInstances
import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
import game.number.standalone.service.{NumberGameGuessAnalyzer, NumberGameSecretGenerator, NumberGameSettings}

object Configuration {
  type HasGamePlayState[F[_], G, A] = StateT[F, GamePlayState[G], A]

  object HasGamePlayState {
    def apply[F[_]: StateT[*[_], GamePlayState[G], A], G, A]: HasGamePlayState[F, G, A] = implicitly
  }

  // GamePlayWithFeedback

  object DefaultGamePlayWithFeedbackBuilder {
    def make[F[_]: Stateful[*[_], GamePlayState[G]]: Monad, S, G, R, FB](
      gamePlayBuilder: GamePlayBuilder[F, G, R, GameContext[G]],
      guessAnalyzer: GuessAnalyzer[G, FB]): GamePlayBuilder[F, G, GuessResultWithFeedback[R, FB], GameContext[G]] = {

      implicit val gamePlayState: Ask[F, GamePlayState[G]] = Stateful[F, GamePlayState[G]].toAsk
      engine.service.feedback.GamePlayBuilder.make[F, G, R, FB](gamePlayBuilder, guessAnalyzer)
    }
  }

//  object DefaultGuessGameService2 {
//    def make[F[_]: Stateful[*[_], GamePlayState[G]]: Monad, S, G: Eq, R, C](
//      gameSettings: GameSettings[F, S],
//      secretGenerator: GameSecretGenerator[F, S, G],
//      gamePlayBuilder: GamePlayBuilder[F, G, R, C]
//    ): GameService[F, G, GuessResult[G]] = { // Статус должен как бы исходить от типа, и автоматически подтягивать из Companion Object. Но он у меня здесь привязан к GuessResultWithFeedback[G, FB]] а не к общему R
//      // Тут происходит создание параметров и больше ничего интересного
//      // Если получиться к сервис именно дописать, т.е. просто т.к сказать присосаться к нему, то возможно
//      // все эти билдеры можно будет убрать. Будет просто одна релизация сервиса с контекстом.
//
//      // 1 Подходит для дефолтной игры
//      val gameContextBuilder = DefaultGameContextBuilder.make(gameSettings, secretGenerator)
//
//      // 2 Подходит для дефолтной игры
//      // val gamePlayBuilder = DefaultGamePlayBuilder.make
//
//      // 3 Теперь только получаем сервис
//      GameServiceWithContext.make[F, S, G, R, C](gameContextBuilder, gamePlayBuilder)
//    }
//  }
//


  object DefaultGuessGameService {
    def make[F[_]: Stateful[*[_], GamePlayState[G]]: Monad, S, G: Eq, FB](
      gameSettings: GameSettings[F, S], // Basic service dependency
      secretGenerator: GameSecretGenerator[F, S, G], // Basic service dependency
    ): GameService[F, G, GuessResult[G]] = { // Статус должен как бы исходить от типа, и автоматически подтягивать из Companion Object. Но он у меня здесь привязан к GuessResultWithFeedback[G, FB]] а не к общему R
      // Тут происходит создание параметров и больше ничего интересного
      // Если получиться к сервис именно дописать, т.е. просто т.к сказать присосаться к нему, то возможно
      // все эти билдеры можно будет убрать. Будет просто одна релизация сервиса с контекстом.

      // 1 Подходит для дефолтной игры
      val gameContextBuilder = DefaultGameContextBuilder.make(gameSettings, secretGenerator)

      // 2 Подходит для дефолтной игры
      val gamePlayBuilder = DefaultGamePlayBuilder.make

      // 3 Теперь только получаем сервис
      GameServiceWithContext.make(gameContextBuilder, gamePlayBuilder)
    }
  }

//  object ServiceWithFeedback2 {
//    def make[F[_] : Stateful[*[_], GamePlayState[G]] : Monad, G: Eq, R, FB](
//      gameService: GameService[F, G, R],
//      guessAnalyzer: GuessAnalyzer[G, FB],
//    ): GameService[F, G, GuessResultWithFeedback[GuessResult[G], FB]] = new GameService[F, G, GuessResultWithFeedback[GuessResult[G], FB]] {
//      def createGame: F[GamePlay[F, G, GuessResultWithFeedback[GuessResult[G], FB]]] =
//        gameService.createGame.map { gamePlay =>
//          new GamePlay[F, G, GuessResultWithFeedback[GuessResult[G], FB]] {
//            def makeGuess(guess: G): F[GuessResultWithFeedback[GuessResult[G], FB]] = {
//              gamePlay.makeGuess(guess), guessAnalyzer.analyze(guess, )
//            }
//          }
//        }
//    }
//  }

  // Создать сущность которая передаёт все зависимости
  object DefaultGuessGameWithFeedbackService {
    def make[F[_] : Stateful[*[_], GamePlayState[G]] : Monad, S, G: Eq, FB](
      gameSettings: GameSettings[F, S], // Basic service dependency
      secretGenerator: GameSecretGenerator[F, S, G], // Basic service dependency
      guessAnalyzer: GuessAnalyzer[G, FB], // Feedback dependency
    ): GameService[F, G, GuessResultWithFeedback[GuessResult[G], FB]] = { // Статус должен как бы исходить от типа, и автоматически подтяшивать из Companion Object. Но он у меня здесь привязан к GuessResultWithFeedback[G, FB]] а не к общему R
      // 1 Подходит для дефолтной игры
      val gameContextBuilder = DefaultGameContextBuilder.make(gameSettings, secretGenerator)

      // 2.1 Подходит для дефолтной игры
      val gamePlayBuilder = DefaultGamePlayBuilder.make

      // 2.2 Для игры с feedback (можно сделать Ops withFeedback)
      val gamePlayWithFeedbackBuilder = DefaultGamePlayWithFeedbackBuilder.make(gamePlayBuilder, guessAnalyzer)

      // 3. Теперь только получаем сервис
      GameServiceWithContext.make(gameContextBuilder, gamePlayWithFeedbackBuilder)
    }

    final class PartiallyApplied[F[_]](val dummy: Boolean = true) extends AnyVal {
      def apply[S, G: Eq, FB](
        gameSettings: GameSettings[F, S],
        secretGenerator: GameSecretGenerator[F, S, G],
        guessAnalyzer: GuessAnalyzer[G, FB]
      )(
        implicit S: Stateful[F, GamePlayState[G]],
        M: Monad[F]
      ) = make[F, S, G, FB](gameSettings, secretGenerator, guessAnalyzer)
    }

    def makeF[F[_]] = new PartiallyApplied[F]
  }

  import GameShowInstances._

  object ConsoleGuessGameApp {
    def make[F[_]: Monad: Console, G, R: Show: GameStatus](parser: GuessParser[G], gameService: GameService[F, G, R]) = {
      val terminal = GameTerminal.make[F, G, R](parser)
      GuessGameApp(gameService, terminal)
    }
  }

  // Тут везде через Ops пайплайны можно построить. Не ясно только как лучше. Думаю что наоборот
  // СonsoleGuessGameApp.fromService(gameService)
  val service = DefaultGuessGameWithFeedbackService.makeF[StateT[IO, GamePlayState[Int], *]](
    NumberGameSettings.make,
    NumberGameSecretGenerator.make,
    NumberGameGuessAnalyzer.make
  )

  val app = ConsoleGuessGameApp.make(_.toInt, service)

//  val app = DefaultGuessGameWithFeedbackApp.makeF[StateT[IO, GamePlayState[Int], *]].apply(
//    NumberGameSettings.make,
//    NumberGameSecretGenerator.make,
//    NumberGameGuessAnalyzer.make,
//    terminal
//  )

//  object DefaultGameService {
//    def make[F[_]: Stateful[*[_], GamePlayState[G]]: Sync, S, G: Eq](gameSettings: GameSettings[F, S], secretGenerator: GameSecretGenerator[F, S, G]): GameServiceWithContext[F, S, G, GuessResult[G], GameContext[G]] = new GameServiceWithContext[F, S, G, GuessResult[G], GameContext[G]] {
//      val gameContextBuilder: GameContextBuilder[F, S, GameContext[G]] =
//        GameContextBuilder.make(gameSettings, secretGenerator)
//
//      val gamePlayBuilder: GamePlayBuilder[F, G, GuessResult[G], GameContext[G]] =
//        core.GamePlayBuilder.make
//    }
//  }

//  object ConsoleHost {
//    def make[F[_]: Console: FlatMap, G, R: Show](
//      service: GameService[F, G, R],
//      guessParser: GuessParser[G]
//    ) = new GuessGameApp[F] {
//      type Guess = G
//      type GuessResult = R
//
//      val gameService: GameService[F, Guess, GuessResult] = service
//
//      val terminal: GameTerminal[F, Guess, GuessResult] =
//        GameTerminal.make(guessParser)
//    }
//  }


  // Оказывается, можно указывать не все generic параметры! :) ??? Наверное нет, всётаки нужно. Там всё остальное указано
//  val numberGameService = DefaultGameService.make(NumberGameSettings.make[MyF[Int, *]], NumberGameSecretGenerator.make[MyF[Int, *]])
//  val numberGameWithFeedbackService = DefaultGameWithFeedbackService.make(numberGameService, NumberGameGuessAnalyzer.make)

//  implicit def optionShow[A](implicit s: Show[A]): Show[Option[A]] = Show.show {
//    case None => ""
//    case Some(a) => s.show(a)
//  }
//
//  implicit def guessResultShow[A]: Show[GuessResult[A]] = Show.show {
//    case GuessResult.AttemptsAvailable => ""
//    case GuessResult.GameFinished(gameResultShow) => gameResultShow.show
//  }
//
//  implicit def guessResultShowWithFB[G, FB](implicit guessResult: Show[domain.GuessResult[G]], fbShow: Show[FB]): Show[GuessResultWithFeedback[domain.GuessResult[G], FB]] = Show.show { result =>
//    val feedback = fbShow.show(result.feedback)
//    if (feedback == "") result.guessResult.show
//    else feedback
//  }

  // val app = ConsoleHost.make(numberGameWithFeedbackService, _.toInt)
}