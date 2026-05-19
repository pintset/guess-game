package game.number.distributed.server.service

import cats._
import cats.implicits._
import cats.effect._
import cats.effect.implicits._
import cats.mtl.Stateful
import engine.core.{GuessGameApp, GuessGameWithContextApp, domain}
import engine.core.domain.GameId
import engine.service.core
import engine.service.core.GamePlay.GamePlayState
import engine.service.core.{GameContext, GameContextBuilder, GamePlayBuilder, GameSettings}
import engine.service.core.GameSession.GameSessionState
import game.number.standalone.service.NumberGameSecretGenerator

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

//object GameApp {
//  def make[F[_]: Sync] = {
//    StatefulRef.of[F, GameSessionState[GamePlayState[Int]]](GameSessionState.empty).map { implicit stateful =>
//      new GuessGameWithContextApp[F] {
//
//        override implicit def F: Monad[F] = implicitly
//
//        override type Settings = this.type
//        override type Guess = Int
//        override type GuessResult = domain.GuessResult[Guess]
//        override type Context = GameContext[Guess]
//
//        override def gameSettings: GameSettings[F, this.type] = ???
//
//        override def gameContextBuilder: GameContextBuilder[F, Settings, Context] = {
//          val secretGenerator = NumberGameSecretGenerator.make
//
//        }
//
//
//        override def gamePlayBuilder: GamePlayBuilder[F, Context, Guess, GuessResult] =
//          engine.service.core.GamePlayBuilder.make[F, Guess]
//
//        override def terminal: core.GameTerminal[F, this.type, this.type] = ???
//
//        override implicit val gameStatus: core.GameStatus[this.type] = ???
//
//
//
//
//
//      }
//    }
//  }
//}
