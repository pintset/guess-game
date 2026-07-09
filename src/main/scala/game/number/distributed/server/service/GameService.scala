package game.number.distributed.server.service

import cats._
import cats.arrow.FunctionK
import cats.data.StateT
import cats.implicits._
import cats.effect._
import cats.effect.std.Queue
import cats.mtl.Stateful
import engine.core.GuessGameApp
import engine.service.core.GamePlay.GamePlayState
import engine.service.core.{GamePlay, GameService, GameSettings, GameStatus, GameTerminal}
import game.number.standalone.app.Configuration.HasGamePlayState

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

//trait ServerGuessGameApp[F[_], G, R] {
//  def guessQueue: Queue[F, G]
//  def guessResultQueue: Queue[F, R]
//  def run: F[R]
//}

final case class ServerGuessGameApp[F[_], G, R](guessQueue: Queue[F, G], guessResultQueue: Queue[F, R], run: F[R])

object HttpServerGameApp {
  def make[F[_]: Applicative, G, R](
    service: GameService[F, G, R],
    guessQueue: Queue[F, G],
    guessResultQueue: Queue[F, R]) = new GuessGameApp[F] {

    type Guess = G
    type GuessResult = R

    val gameService: GameService[F, Guess, GuessResult] = service

    val terminal: GameTerminal[F, Guess, GuessResult] =
      GameTerminal.make(guessQueue, guessResultQueue)
  }
}

// Мне нужен только GamePlay. Отвечать нужно только результатом. А потом ещё нужно будет сделать опцию удаления игры
// из стейта, если она была завершена

trait ServerGameService[F[_], S, G, R] {
  def createGame(settings: S): F[GamePlay[F, G, R]]
}

trait GameAppBuilder[F[_], S, G, R] {
  def creatGameApp(settings: S): F[ServerGuessGameApp[F, G, R]]
}

object ServerGameAppBuilder {
  def functionK[F[_]: Applicative, G] = new FunctionK[F, HasGamePlayState[F, G, *]] {
    def apply[A](fa: F[A]): StateT[F, GamePlayState[G], A] =
      StateT.liftF(fa)
  }

  def make[F[_]: Async, S, G, R: GameStatus](serviceBuilder: S => GameService[StateT[F, GamePlayState[G], *], G, R]) = new GameAppBuilder[F, S, G, R] {
    def creatGameApp(settings: S): F[ServerGuessGameApp[F, G, R]] =
        for {
          guessQueue <- Queue.synchronous[F, G]
          guessQueueS: Queue[StateT[F, GamePlayState[G], *], G] = guessQueue.mapK(functionK)
          guessResultQueue <- Queue.synchronous[F, R]
          guessResultQueueS: Queue[StateT[F, GamePlayState[G], *], R] = guessResultQueue.mapK(functionK)
        } yield ServerGuessGameApp(
          guessQueue,
          guessResultQueue,
          HttpServerGameApp.make(serviceBuilder(settings), guessQueueS, guessResultQueueS).run.runA(GamePlayState.initial)
        )
  }
}