package engine.service.core

import cats._
import cats.implicits._
import cats.mtl._
import cats.effect._
import engine.core.domain.GameId
import engine.service.core.GamePlay.GamePlayState
import engine.core.syntax.StatefulOps
import engine.core.domain._
import engine.service.core.GameSession.GameSessionState

import java.util.UUID

trait GameContextBuilder[F[_], S, C] {
  def buildContext: F[C]
}

case class GameContext[A](answer: A)

// Конкретная серверная реализация
object DefaultGameContextBuilder {
  def make[F[_]: FlatMap, S, G](
    gameSettings: GameSettings[F, S],
    secretGenerator: GameSecretGenerator[F, S, G]
  ): GameContextBuilder[F, S, GameContext[G]] = new GameContextBuilder[F, S, GameContext[G]] {
    def buildContext: F[GameContext[G]] = {
      (gameSettings.getSettings >>= secretGenerator.generateSecret).map(GameContext)
    }
  }
}

trait GamePlayBuilder[F[_], G, R, C] {
  def buildGamePlay(gameContext: C): F[GamePlay[F, G, R]]
}

// Конкретная СЕРВЕРНАЯ реализация
// Как её сделать не серверной? Нужно убрать GamePlayState
object DefaultGamePlayBuilder {
  // TODO GameContext сразу передаётся в GamePlay. GamePlayBuilder как бы не нужен получается.
  def make[F[_]: Monad: Stateful[*[_], GamePlayState[G]], G: Eq]: GamePlayBuilder[F, G, GuessResult[G], GameContext[G]] = new GamePlayBuilder[F, G, GuessResult[G], GameContext[G]] {
    override def buildGamePlay(gameContext: GameContext[G]): F[GamePlay[F, G, GuessResult[G]]] = {
      DefaultGamePlay.make[F, G](gameContext.answer).pure[F]
    }
  }
}

trait GameService[F[_], G, R] {
  def createGame: F[GamePlay[F, G, R]]
}

// Этот не зависит от типов. Поэтому default добавлять не нужно
object GameServiceWithContext {
  def make[F[_]: FlatMap, S, G, R, C](
    gameContextBuilder: GameContextBuilder[F, S, C],
    gamePlayBuilder: GamePlayBuilder[F, G, R, C]
  ): GameService[F, G, R] = new GameService[F, G, R] {
    def createGame: F[GamePlay[F, G, R]] =
      gameContextBuilder.buildContext >>= gamePlayBuilder.buildGamePlay
  }
}

//abstract class GameServiceWithContext[F[_]: FlatMap, S, G, R, C] extends GameService[F, G, R] {
//  def gameContextBuilder: GameContextBuilder[F, S, C]
//  def gamePlayBuilder: GamePlayBuilder[F, G, R, C]
//
//  def createGame: F[GamePlay[F, G, R]] =
//    gameContextBuilder.buildContext >>= gamePlayBuilder.buildGamePlay
//}

//// Программа
//case class GameService[F[_]: FlatMap, Settings, Context, Guess, GuessResult](
//    gameContextBuilder: GameContextBuilder[F, Settings, Context],
//    gamePlayBuilder: GamePlayBuilder[F, Context, Guess, GuessResult]
//  ) {
//
//  def createGame(gameSettings: Settings): F[GamePlay[F, Guess, GuessResult]] = {
//// gameSettings по сути конвертируются в GameContext а на его основе создаётся GamePlay
//// причём GameSessionState — это общая часть в точ силе и для клиента?
//// GameSessionState хранит множество игр. В случае клиента — это будет одна игра. В случае сервера — множество игр
//// Т.е. опять же, если у тебя хранится много игр — это серверная реализация. А ещё у тебя могла быть одна игра
//// В целом, можно было реализовать и одну. Точнее, было бы здорово, чтобы от стейта ты вообще не зависел.
//// Чтобы стейт мог быть даже ординарным
//// Что такое GameContext? Это ReadOnly this. По сути это — handle на игру, или референс на конкретный инстанс. Это он и есть
//// Ты его просто упаковываешь внутрь класса GamePlay, и именно GameService фактически является конструктором игры.
//// GameContext – это readOnly this составляющая
//// Тут чем то похоже на файберы. Тебе возвращается что-то (пульт управления) через что ты можешь удаленно чем-то управлять
//    gameContextBuilder.buildContext(gameSettings) >>=
//      gamePlayBuilder.buildGamePlay
//  }
//}

//object GameService {
//  def make[F[_]: FlatMap, S, G, R, C](
//      gameContextBuilder: GameContextBuilder[F, S, C],
//      gamePlayBuilder: GamePlayBuilder[F, G, R, C]): GameService[F, G, R] = new GameService[F, G, R] {
//    def createGame: F[GamePlay[F, G, R]] =
//      gameContextBuilder.buildContext >>= gamePlayBuilder.buildGamePlay
//  }
//}