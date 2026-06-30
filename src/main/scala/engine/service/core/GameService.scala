package engine.service.core

import cats._
import cats.implicits._
import cats.mtl._
import cats.effect._
import engine.core.domain.GameId
import engine.service.core.GamePlay.GamePlayState
import engine.core.syntax.StatefulOps
import engine.core.domain
import engine.service.core.GameSession.GameSessionState

import java.util.UUID

trait GameContextBuilder[F[_], S, C] {
  def buildContext(gameSettings: S): F[C]
}

case class GameContext[A](answer: A)

// Конкретная серверная реализация
object GameContextBuilder {
  def make[F[_]: Sync, S, G](secretGenerator: GameSecretGenerator[F, S, G]): GameContextBuilder[F, S, GameContext[G]] = new GameContextBuilder[F, S, GameContext[G]] {
    override def buildContext(gameSettings: S): F[GameContext[G]] =
      secretGenerator.generateSecret(gameSettings).map(GameContext)
  }
}

trait GamePlayBuilder[F[_], G, R, C] {
  def buildGamePlay(gameContext: C): F[GamePlay[F, G, R]]
}

// Конкретная СЕРВЕРНАЯ реализация
// Как её сделать не серверной? Нужно убрать GamePlayState
object GamePlayBuilder {
  // TODO GameContext сразу передаётся в GamePlay. GamePlayBuilder как бы не нужен получается.
  def make[F[_]: Monad: Stateful[*[_], GamePlayState[Guess]], Guess: Eq]: GamePlayBuilder[F, Guess, domain.GuessResult[Guess], GameContext[Guess]] = new GamePlayBuilder[F, Guess, domain.GuessResult[Guess], GameContext[Guess]] {
    override def buildGamePlay(gameContext: GameContext[Guess]): F[GamePlay[F, Guess, domain.GuessResult[Guess]]] = {
      GamePlay.make[F, Guess](gameContext.answer).pure[F]
    }
  }
}

trait GameService[F[_], S, G, R] {
  def createGame(gameSettings: S): F[GamePlay[F, G, R]]
}

trait GameServiceNew[F[_], G, R] {
  def createGame: F[GamePlay[F, G, R]]
}

abstract class GameServiceWithContext[F[_]: FlatMap, S, G, R, C] extends GameService[F, S, G, R] {
  def gameContextBuilder: GameContextBuilder[F, S, C]
  def gamePlayBuilder: GamePlayBuilder[F, G, R, C]

  def createGame(gameSettings: S): F[GamePlay[F, G, R]] =
    gameContextBuilder.buildContext(gameSettings) >>= gamePlayBuilder.buildGamePlay
}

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

object GameService {
  def make[F[_]: FlatMap, Settings, Guess, GuessResult, Context](
      gameContextBuilder: GameContextBuilder[F, Settings, Context],
      gamePlayBuilder: GamePlayBuilder[F, Guess, GuessResult, Context]): GameService[F, Settings, Guess, GuessResult] = new GameService[F, Settings, Guess, GuessResult] {
    def createGame(gameSettings: Settings): F[GamePlay[F, Guess, GuessResult]] =
      gameContextBuilder.buildContext(gameSettings) >>= gamePlayBuilder.buildGamePlay
  }
}