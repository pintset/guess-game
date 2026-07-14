package game.number.standalone.app

import cats.{Eq, FlatMap, Monad, Show}
import cats.effect._
import cats.data.StateT
import cats.effect.std.Console
import cats.implicits.{catsSyntaxFlatMapOps, catsSyntaxTuple2Semigroupal, toFlatMapOps, toFunctorOps, toShow}
import cats.mtl.{Ask, Stateful}
import engine.core.domain.GuessResult
import engine.core.syntax.StatefulOps
import engine.core.{GuessGameApp, StatefulRef, domain}
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core
import engine.service.core.GamePlay.GamePlayState
import engine.service.core.{DefaultGamePlay, GameContextBuilder, GamePlay, GamePlayBuilder, GameSecretGenerator, GameService, GameServiceWithContext, GameSettings, GameStatus, GameTerminal, GuessParser, SecretProvider}
import engine.service.core.GameSession.GameSessionState
import engine.service.feedback.GuessAnalyzer
import game.number.standalone.app.config.GameShowInstances
import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
import game.number.standalone.service.{NumberGameGuessAnalyzer, NumberGameSecretGenerator, NumberGameSettings}

object Configuration {

  object DefaultGameService {
    def make[F[_]: Concurrent, G: Eq](secretProvider: SecretProvider[F, G]): GameService[F, G, GuessResult[G], GamePlayState[G]] =
      new GameService[F, G, GuessResult[G], GamePlayState[G]] {
        def createGame: F[GamePlay[F, G, GuessResult[G], GamePlayState[G]]] =
          StatefulRef.of(GamePlayState.initial[G]).flatMap { implicit gamePlayState =>
            secretProvider.getSecret.map(DefaultGamePlay.make(_))
          }
      }
  }

  object DefaultGameWithFeedbackService {
    def make[F[_]: Monad, G, R, FB, S](
      gameService: GameService[F, G, R, S],
      secretProvider: SecretProvider[F, G],
      guessAnalyzer: GuessAnalyzer[G, S, FB]): GameService[F, G, GuessResultWithFeedback[R, FB], S] =
      new GameService[F, G, GuessResultWithFeedback[R, FB], S] {
        def createGame: F[GamePlay[F, G, GuessResultWithFeedback[R, FB], S]] =
          gameService.createGame.map { baseGamePlay =>
            new GamePlay[F, G, GuessResultWithFeedback[R, FB], S] {
              def makeGuess(guess: G): F[GuessResultWithFeedback[R, FB]] = {
                baseGamePlay.makeGuess(guess)
                  .flatMap { guessResult =>
                    (secretProvider.getSecret, baseGamePlay.snapshot).mapN { (secret, state) =>
                        GuessResultWithFeedback(guessResult, guessAnalyzer.analyze(guess, secret, state))
                    }
                  }
              }

              def snapshot: F[S] =
                baseGamePlay.snapshot
            }
          }
      }
  }

  object DefaultConsoleGuessGameApp {
    final class PartiallyApplied[F[_]](val dummy: Boolean = true) extends AnyVal {
      def apply[G: Eq, FB](
        secretGenerator: GameSecretGenerator[F, G],
        guessAnalyzer: GuessAnalyzer[G, GamePlayState[G], FB],
        guessParser: GuessParser[G]
      )(
        implicit S: Show[GuessResultWithFeedback[GuessResult[G], FB]],
        C: Console[F],
        CC: Concurrent[F]
      ): F[GuessGameApp[F, G, GuessResultWithFeedback[GuessResult[G], FB], GamePlayState[G]]] =
        SecretProvider.make(secretGenerator)
          .map { secretProvider =>
            val gameService = DefaultGameService.make(secretProvider)
            DefaultGameWithFeedbackService.make(gameService, secretProvider, guessAnalyzer) }
          .map { gameService =>
            val terminal = GameTerminal.make(guessParser)
            GuessGameApp(gameService, terminal)
          }
    }

    def make[F[_]]: PartiallyApplied[F] = new PartiallyApplied[F]
  }

  import GameShowInstances._

  val app = DefaultConsoleGuessGameApp.make[IO](
    NumberGameSecretGenerator.make(NumberGameSettings.make),
    NumberGameGuessAnalyzer.make,
    _.toInt
  )

  // GamePlayWithFeedback

//  object DefaultGamePlayWithFeedbackBuilder {
//    def make[F[_]: Monad, S, G, R, FB](
//      gamePlayBuilder: GamePlayBuilder[F, G, R, GamePlayState[G], GameContext[G]],
//      guessAnalyzer: GuessAnalyzer[G, FB]): GamePlayBuilder[F, G, GuessResultWithFeedback[R, FB], GamePlayState[G], GameContext[G]] = {
//
//      engine.service.feedback.GamePlayBuilder.make[F, G, R, FB](gamePlayBuilder, guessAnalyzer)
//    }
// }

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


//  object DefaultGuessGameService {
//    def make[F[_]: Monad: Ref.Make, S, G: Eq, FB](
//      gameSettings: GameSettings[F, S], // Basic service dependency
//      secretGenerator: GameSecretGenerator[F, S, G], // Basic service dependency
//    ): GameService[F, G, GuessResult[G], GamePlayState[G]] = { // Статус должен как бы исходить от типа, и автоматически подтягивать из Companion Object. Но он у меня здесь привязан к GuessResultWithFeedback[G, FB]] а не к общему R
//      // Тут происходит создание параметров и больше ничего интересного
//      // Если получиться к сервис именно дописать, т.е. просто т.к сказать присосаться к нему, то возможно
//      // все эти билдеры можно будет убрать. Будет просто одна релизация сервиса с контекстом.
//
//      // 1 Подходит для дефолтной игры
//      val gameContextBuilder = DefaultGameContextBuilder.make(gameSettings, secretGenerator)
//
//      // 2 Подходит для дефолтной игры
//      val gamePlayBuilder = DefaultGamePlayBuilder.make
//
//      // 3 Теперь только получаем сервис
//      GameServiceWithContext.make(gameContextBuilder, gamePlayBuilder)
//    }
//  }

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
//  object DefaultGuessGameWithFeedbackService {
//    def make[F[_]: Monad: Ref.Make, S, G: Eq, FB](
//      gameSettings: GameSettings[F, S], // Basic service dependency
//      secretGenerator: GameSecretGenerator[F, S, G], // Basic service dependency
//      guessAnalyzer: GuessAnalyzer[G, FB], // Feedback dependency
//    ): GameService[F, G, GuessResultWithFeedback[GuessResult[G], FB], GamePlayState[G]] = { // Статус должен как бы исходить от типа, и автоматически подтяшивать из Companion Object. Но он у меня здесь привязан к GuessResultWithFeedback[G, FB]] а не к общему R
//      // 1 Подходит для дефолтной игры
//      val gameContextBuilder = DefaultGameContextBuilder.make(gameSettings, secretGenerator)
//
//      // 2.1 Подходит для дефолтной игры
//      val gamePlayBuilder = DefaultGamePlayBuilder.make
//
//      // 2.2 Для игры с feedback (можно сделать Ops withFeedback)
//      val gamePlayWithFeedbackBuilder = DefaultGamePlayWithFeedbackBuilder.make(gamePlayBuilder, guessAnalyzer)
//
//      // 3. Теперь только получаем сервис
//      GameServiceWithContext.make(gameContextBuilder, gamePlayWithFeedbackBuilder)
//    }
//
//    final class PartiallyApplied[F[_]](val dummy: Boolean = true) extends AnyVal {
//      def apply[S, G: Eq, FB](
//        gameSettings: GameSettings[F, S],
//        secretGenerator: GameSecretGenerator[F, S, G],
//        guessAnalyzer: GuessAnalyzer[G, FB]
//      )(
//        implicit R: Ref.Make[F],
//        M: Monad[F]
//      ) = make[F, S, G, FB](gameSettings, secretGenerator, guessAnalyzer)
//    }
//
//    def makeF[F[_]] = new PartiallyApplied[F]
//  }

//  object ConsoleGuessGameApp {
//    def make[F[_]: Monad: Console, G, R: Show: GameStatus, S](parser: GuessParser[G], gameService: GameService[F, G, R, S]) = {
//      val terminal = GameTerminal.make[F, G, R](parser)
//      GuessGameApp(gameService, terminal)
//    }
//  }

  // Тут везде через Ops пайплайны можно построить. Не ясно только как лучше. Думаю что наоборот
  // СonsoleGuessGameApp.fromService(gameService)
//  val service = DefaultGuessGameWithFeedbackService.makeF[IO](
//    NumberGameSettings.make,
//    NumberGameSecretGenerator.make,
//    NumberGameGuessAnalyzer.make
//  )
//
//  val app = ConsoleGuessGameApp.make(_.toInt, service)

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