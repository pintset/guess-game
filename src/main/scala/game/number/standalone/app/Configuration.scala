package game.number.standalone.app

import cats.{Eq, FlatMap, Monad, Show}
import cats.effect._
import cats.effect.std.Console
import cats.implicits.{catsSyntaxTuple2Semigroupal, toFlatMapOps, toFunctorOps}
import engine.core.domain.GuessResult
import engine.core.{GuessGameApp, StatefulRef}
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core.GamePlay.{GamePlayState, GamePlayWithView}
import engine.service.core.{DefaultGamePlay, DefaultGuessGameAnalyzer, GamePlay, GameSecretGenerator, GameService, GameSettings, GameStatus, GameTerminal, GameView, GuessParser}
import engine.service.feedback.GuessAnalyzer
import fs2.Stream.PartiallyAppliedFromIterator
import game.number.GuessNumberGame
import game.number.standalone.app.Configuration.GamePlayFactory
import game.number.standalone.app.config.GameShowInstances
import game.number.standalone.model.domain.{GuessNumberGameFeedback, GuessNumberGameSettings}
import game.number.standalone.service.{GuessResultWithFeedbackAnalyzer, NumberGameGuessAnalyzer, NumberGameSecretGenerator}

object Configuration {
  // TODO Просто сделай потом тип NumberOfAttempts, и будет всё понятно
  type GamePlayFactory[F[_], G, R, V] = (G, Int, GuessAnalyzer[G, V, R]) => F[GamePlay[F, G, R]]

  // Содержимое фактори перехало прямо в GamePlayWithView
//  object DefaultGamePlayFactory {
//    // Подсунуть сюда стейт в качестве параметра? Начальное значение?
//    def make[F[_]: Concurrent, G: Eq](numberOfAttempts: Int) = new GamePlayWithViewFactory[F, G, GuessResult[G], GamePlayState[G]] {
//      def buildGamePlay(secret: G): F[GamePlayWithView[F, G, GuessResult[G], GamePlayState[G]]] =
//        StatefulRef.of(GamePlayState.initial[G](numberOfAttempts)).map { implicit gamePlayState =>
//          val gamePlay = DefaultGamePlay.make(secret)
//
//          new GamePlay[F, G, GuessResult[G]] with GameView[F, GamePlayState[G]]{
//            def makeGuess(guess: G): F[GuessResult[G]] = gamePlay.makeGuess(guess)
//            def view: F[GamePlayState[G]] = gamePlayState.get
//          }
//        }
//    }
//
////    final class PartiallyApplied[F[_]](val dummy: Boolean = true) extends AnyVal {
////      def apply[G: Eq](implicit C: Concurrent[F]): GamePlayFactory[F, G, GuessResult[G], GamePlayState[G]] =
////        secret =>
////          StatefulRef.of(GamePlayState.initial[G]).map { implicit gamePlayState => DefaultGamePlay.make(secret) }
////    }
////
////    def make[F[_]] = new PartiallyApplied[F]
//  }

  // Также отдельное V тебе позволит в FeedbackGamePlay иметь свой стейт отдельный инкапсулированный, к примеру.
  // Который может менять только он, но генерировать какое-то другое V можно в складчину так сказать с другим сервисом
//  object DefaultGamePlayWithFeedbackFactory {
//    def make[F[_]: Monad, G, R, V, FB](
//      gamePlayWithViewFactory: GamePlayWithViewFactory[F, G, R, V],
//      guessAnalyzer: GuessAnalyzer[G, V, FB]
//    ): GamePlayFactory[F, G, GuessResultWithFeedback[R, FB]] =
//      secret =>
//        gamePlayWithViewFactory.buildGamePlay(secret).map { baseGamePlay =>
//          guess =>
//            for {
//              guessResult <- baseGamePlay.makeGuess(guess)
//              state <- baseGamePlay.view // Read-only. Can be modified only by original GamePlay
//            } yield GuessResultWithFeedback(guessResult, guessAnalyzer.analyze(guess, secret, state))
//        }

//    final class PartiallyApplied[F[_]](val dummy: Boolean = true) extends AnyVal {
//      def apply[G, R, V, FB](
//        guessAnalyzer: GuessAnalyzer[G, V, FB],
//        gamePlayFactory: GamePlayFactory[F, G, R, V]
//      )(implicit M: Monad[F]): GamePlayFactory[F, G, GuessResultWithFeedback[R, FB], V] =
//        secret =>
//          gamePlayFactory.buildGamePlay(secret).map { baseGamePlay =>
//            new GamePlay[F, G, GuessResultWithFeedback[R, FB], V] {
//              def makeGuess(guess: G): F[GuessResultWithFeedback[R, FB]] =
//                for {
//                  guessResult <- baseGamePlay.makeGuess(guess)
//                  state <- baseGamePlay.view // Read-only. Can be modified only by original GamePlay
//                } yield GuessResultWithFeedback(guessResult, guessAnalyzer.analyze(guess, secret, state))
//
//              def view: F[V] =
//                baseGamePlay.view
//            }
//      }
//    }
//
//    def make[F[_]] = new PartiallyApplied[F]
//  }

  trait GameConfig[S] {
    def maxAttempts(settings: S): Int
  }

  object GameConfig {
    def apply[S: GameConfig]: GameConfig[S] = implicitly
  }

  object GameService {
//    final class PartiallyApplied[F[_]](val dummy: Boolean = true) extends AnyVal {
//      def apply[G, R, V](
//        secretGenerator: GameSecretGenerator[F, G],
//        gamePlayFactory: GamePlayFactory[F, G, R, V]
//      )(implicit C: Concurrent[F]): GameService[F, G, R, V] =
//        new GameService[F, G, R, V] {
//          def createGame: F[GamePlay[F, G, R, V]] =
//            secretGenerator.generateSecret >>= gamePlayFactory.buildGamePlay
//        }
//    }
//
//    def make[F[_]] = new PartiallyApplied[F]

    // TODO Вот это можно описать как программу, наверное
    // Просто на стороне клиента у тебя никаких настроек нет, с одной стороны, с другой — уже есть
    // Ты будешь отправлять там количество попыток. Там для gamePlay не нужно ничего.
    // Второй вариант — вынести сеттинги на уровень сервиса (createGame) и тогда они будут доступны тебе как замыкание
    // И ты сможешь обращаться к ним в том числе из buildGamePlay
    // Тут в целом всё норм, кроме того что это программа. Это не похоже на интерпретатор ни разу. Хочется просто функцию
    // createGame написать, и всё.
    // Если гейм плей у меня зависит от секрета, а он от него зависит, то он должен его принимать. Как создасть gamePlay без секрета?
    // TODO Тут думаю что можно сделать будет программу. Попозже
    def make[F[_]: Concurrent, S: GameConfig, G, R, V](
      secretGenerator: GameSecretGenerator[F, S, G],
      guessAnalyzer: GuessAnalyzer[G, V, R],
      gamePlayFactory: GamePlayFactory[F, G, R, V]
    ): GameService[F, S, G, R] =
      new GameService[F, S, G, R] {
        def createGame(settings: S): F[GamePlay[F, G, R]] = {
          // Можно абстрагировать секрет. Ввести конкретный тип, GameContext[G]
          // Тогда ты получаешь настройки. На основании их ты генерируешь Context. В целом, ты можешь это делать сразу в рамках GameSettings?
          // Но ты тогда можешь спрятать SecretGenerator. В таком случае я просто возвращаюсь к gamePlayBuilder(gamePlayFactory), и к gameContextBuilder(gameContextFactory)
          // gameSettings.getSettings >>= gameContext.buildContext >>= gamePlayFactory.buildGamePlay

          for {
            secret <- secretGenerator.generateSecret(settings)
            gamePlay <- gamePlayFactory.apply(secret, GameConfig[S].maxAttempts(settings), guessAnalyzer)
          } yield gamePlay
        }
      }
  }

  // Имеет смысл как тот самый хост. Терминал создаётся здесь
  // Но проще наверное сделать Ops: toConsoleApp(guessParser)
//  object ConsoleGuessGameApp {
//    final class PartiallyApplied[F[_]](val dummy: Boolean = true) extends AnyVal {
//      def apply[S, G, R: Show: GameStatus](
//        gameSettings: GameSettings[F, S],
//        gameService: GameService[F, S, G, R],
//        guessParser: GuessParser[G]
//      )(implicit
//        M: Monad[F],
//        C: Console[F]
//      ): GuessGameApp[F, R] = {
//        val terminal = GameTerminal.make(guessParser)
//        GuessGameApp(gameSettings, gameService, terminal)
//      }
//    }
//
//    def make[F[_]]: PartiallyApplied[F] = new PartiallyApplied[F]
//
////    def make[F[_]: Monad: Console, G, R: Show: GameStatus](
////      gameService: GameService[F, G, R],
////      guessParser: GuessParser[G]
////    ): GuessGameApp[F, G, R] = {
////      val terminal = GameTerminal.make(guessParser)
////      GuessGameApp(gameService, terminal)
////    }
//  }

  // TODO Тоже думаю можно сделать из этого программу
  object DefaultGameService {
    final class PartiallyApplied[F[_]](val dummy: Boolean = true) extends AnyVal {
      def apply[S: GameConfig, G: Eq, FB](
        secretGenerator: GameSecretGenerator[F, S, G],
        feedbackGuessAnalyzer: GuessAnalyzer[G, GamePlayState[G], FB]
      )(implicit C: Concurrent[F]): GameService[F, S, G, GuessResultWithFeedback[GuessResult[G], FB]] = {
        GameService.make(
          secretGenerator,
          (DefaultGuessGameAnalyzer.make[G], feedbackGuessAnalyzer).mapN(GuessResultWithFeedback.apply),
          DefaultGamePlay.make[F, G, GuessResultWithFeedback[GuessResult[G], FB]]
        )
      }
    }

    def make[F[_]] = new PartiallyApplied[F]

//    def make[F[_]: Concurrent, S: GameConfig, G: Eq, FB](
//      secretGenerator: GameSecretGenerator[F, S, G],
//      feedbackGuessAnalyzer: GuessAnalyzer[G, GamePlayState[G], FB]
//    ) =
//      GameService.make(
//        secretGenerator,
//        (DefaultGuessGameAnalyzer.make[G], feedbackGuessAnalyzer).mapN(GuessResultWithFeedback.apply),
//        DefaultGamePlay.make[F, G, GuessResultWithFeedback[GuessResult[G], FB]]
//      )
  }

//  object ConsoleApp {
//    final class PartiallyApplied[F[_]](val dummy: Boolean = true) extends AnyVal {
//      def apply[S: GameConfig, G: Eq, R: GameStatus, V](
//        gameSettings: GameSettings[F, S],
//        secretGenerator: GameSecretGenerator[F, S, G],
//        guessAnalyzer: GuessAnalyzer[G, V, R],
//        gamePlayFactory: GamePlayFactory[F, G, R, V],
//        parser: GuessParser[G]
//      )(implicit C: Concurrent[F], T: Console[F], S: Show[R]): GuessGameApp[F, G, R] = {
//        val gameService = GameService.make[F, S, G, R, V](
//          gameSettings,
//          secretGenerator,
//          guessAnalyzer,
//          gamePlayFactory
//        )
//
//        DefaultConsoleGuessGameApp.make[F, G, R](gameService, parser)
//      }
//    }
//
//    def make[F[_]] = new PartiallyApplied[F]
//  }

  /////

  // !!!!! GuessGameApp – это и есть ConsoleHost

//  case class ConsoleHost[F[_], S](
//    gameSettings: GameSettings[F, S],
//
//  )
//
//  object ConsoleHost {
//    def make[F[_]: Monad: Console: FlatMap, G, R: Show: GameStatus](
//      service: GameService[F, G, R],
//      guessParser: GuessParser[G]
//    ) = {
//      val gameService: GameService[F, G, R] = service
//
//      val terminal: GameTerminal[F, G, R] =
//        GameTerminal.make(guessParser)
//
//      GuessGameApp(gameService, terminal)
//    }
//  }

  //////

//  import GameShowInstances._
//  implicit val gameConfig: GameConfig[GuessNumberGameSettings] = _.maxNumberOfAttempts
//
//  val app = ConsoleGuessGameApp.make[IO](
//    // Эта штука клиентская, консольная. Можно сказать, что она, в некотором смысле, относится к терминалу. А если ещё точнее — К ХОСТУ.
//    GuessNumberGame.Console.settings, // Это потребность любого хоста, как серверного, так и консольного
//
//    // Вот это можно выделить в NumberGameService. И переиспользовать в сервере.
//    // Можно сделать тип — Generic config, или что-то типа того, который будет состоять из трёх полей,
//    // и его можно будет передавать куда хочешь. В некотором смысле, GameService и есть этот тип, только с дополнителььными
//    // фичами. Но это, кстати, не совсем так. Осталась проблема в сеттингах!
//    // Потому что в сервере у тебя будет другой источник сеттингов. Если ты сможешь решить этот вопрос, то у тебя получится
//    // твоя базовая сущность. Пока что она состоит из генератора и аналайзера. Это то что определяется однозначно для игры.
//    GuessNumberGame.service,
//
//    _.toInt // Это потребность конкретного терминала (консольного). В целом, это может быть зашито прямо в него (как те же кодеки в случае сервера)
//  )

  //////

//  type G = Int
//  type R = GuessResult[G]
//  type FB = Option[GuessNumberGameFeedback]
//  type ComposedR = GuessResultWithFeedback[R, FB]
//  type V = GamePlayState[G]
//
//  implicit val gameConfig: GameConfig[GuessNumberGameSettings] = _.maxNumberOfAttempts
//
//  import GuessAnalyzer._
//  val guessAnalyzer = (DefaultGuessGameAnalyzer.make[Int], NumberGameGuessAnalyzer.make).mapN(GuessResultWithFeedback.apply)
//
//  import GameShowInstances._
//  val app = ConsoleApp.make[IO](
//    NumberGameSettings.make,
//    NumberGameSecretGenerator.make,
//
//    guessAnalyzer,
//    DefaultGamePlay.make[IO, G, ComposedR],
//    _.toInt
//  )
//
//  // Новый консоль хост. Разобраться, и всё унифицировать.
//  // Тут фишка чисто в том, что GameService приходит извне, порождается
//  object ConsoleHost {
//    def make[F[_]: Monad: Console: FlatMap, G, R: Show: GameStatus](
//      service: GameService[F, G, R],
//      guessParser: GuessParser[G]
//    ) = {
//      val gameService: GameService[F, G, R] = service
//
//      val terminal: GameTerminal[F, G, R] =
//        GameTerminal.make(guessParser)
//
//      GuessGameApp(gameService, terminal)
//    }
//  }

  //////
//  val gamePlayFactory = DefaultGamePlayWithFeedbackFactory.make(
//    DefaultGamePlayFactory.make[IO, Int],
//    NumberGameGuessAnalyzer.make
//  )
//
//  val gameService = GameService.make(
//    NumberGameSecretGenerator.make(NumberGameSettings.make[IO]),
//    gamePlayFactory
//  )
//
//  import GameShowInstances._
//  val app = DefaultConsoleGuessGameApp.make(gameService, _.toInt)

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