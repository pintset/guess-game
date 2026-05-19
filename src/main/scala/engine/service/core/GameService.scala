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

trait GameContextBuilder[F[_], Settings, Context] {
  // type Settings = A
  // type Context = B

  def buildContext(gameSettings: Settings): F[Context]
}

case class GameContext[A](gameId: GameId, answer: A)
case class NewGameContext[A](answer: A)

// Конкретная серверная реализация
object GameContextBuilder {
  def make[F[_]: Sync, Settings, Guess](secretGenerator: GameSecretGenerator[F, Guess, Settings]): GameContextBuilder[F, Settings, GameContext[Guess]] = new GameContextBuilder[F, Settings, GameContext[Guess]] {
    override def buildContext(gameSettings: Settings): F[GameContext[Guess]] =
      (Sync[F].delay(GameId(UUID.randomUUID())), secretGenerator.generateSecret(gameSettings)).mapN(GameContext)
  }

  def newMake[F[_]: Sync, Settings, Guess](secretGenerator: GameSecretGenerator[F, Guess, Settings]): GameContextBuilder[F, Settings, NewGameContext[Guess]] = new GameContextBuilder[F, Settings, NewGameContext[Guess]] {
    override def buildContext(gameSettings: Settings): F[NewGameContext[Guess]] =
      secretGenerator.generateSecret(gameSettings).map(NewGameContext)
  }
}

trait GamePlayBuilder[F[_], Context, Guess, GuessResult] {
  def buildGamePlay(gameContext: Context): F[GamePlay[F, Guess, GuessResult]]
}

// Конкретная СЕРВЕРНАЯ реализация
// Как её сделать не серверной? Нужно убрать GamePlayState
object GamePlayBuilder {
  def make[F[_]: Monad: Stateful[*[_], GameSessionState[GamePlayState[Guess]]], Guess: Eq]: GamePlayBuilder[F, GameContext[Guess], Guess, domain.GuessResult[Guess]] = new GamePlayBuilder[F, GameContext[Guess], Guess, domain.GuessResult[Guess]] {
    override def buildGamePlay(gameContext: GameContext[Guess]): F[GamePlay[F, Guess, domain.GuessResult[Guess]]] =
      Stateful[F, GameSessionState[GamePlayState[Guess]]].modify { gameSessionState =>
        // TODO GamePlayState тоже будет отличаться — разный в клиентской части и в серверной
        // На стороне клиента не нужно хранить количество попыток. Пусть сервер считает
        // А клиент будет выводить ошибки. Т.е. логика игры будет полностью вращаться на сервере
        // А шаги будут повторяться до тех пор пока сервер позволит.

        // Тут всё вроде норм. Это может подойти и под реализацию клиента
        // Только на UI тут будет другой gamePlayState
        // Будет ли он вообще? В ординарном клиенте (который не поддерживает несколько игр одновременно)
        // это будет пустая мапка. Таким образом эта штука тут не нужна. Это будет gameId -> Unit

        // Не ясно нужен ли тут стейт вообще или нужна просто обычная мапка тогда
        // На сервере нужен стейт или мапка, а на клиенте ничего не нужно.
        // А значит пихать это в сессию?
        gameSessionState.updateGame(gameContext.gameId, GamePlayState.initial)
      }.as {
        implicit val gamePlayState: Stateful[F, GamePlayState[Guess]] =
          Stateful[F, GameSessionState[GamePlayState[Guess]]].zoom(_.getGame(gameContext.gameId)) { (gamesState, gamePlayState) =>
            gamesState.updateGame(gameContext.gameId, gamePlayState)
          }

        // TODO Может оставить обычный map? Как раньше снаружи.
        // Для этого убери на выдаче. Возвращаемое значение должно быть просто GamePlay[F, Guess]
        GamePlay.make[F, Guess](gameContext.answer)
      }
  }

  // TODO GameContext сразу передаётся в GamePlay. GamePlayBuilder как бы не нужен получается.
  def newMake[F[_]: Monad: Stateful[*[_], GamePlayState[Guess]], Guess: Eq]: GamePlayBuilder[F, NewGameContext[Guess], Guess, domain.GuessResult[Guess]] = new GamePlayBuilder[F, NewGameContext[Guess], Guess, domain.GuessResult[Guess]] {
    override def buildGamePlay(gameContext: NewGameContext[Guess]): F[GamePlay[F, Guess, domain.GuessResult[Guess]]] = {
      GamePlay.make[F, Guess](gameContext.answer).pure[F]
    }
  }
}

trait GameService[F[_], Settings, Guess, GuessResult] {
  def createGame(gameSettings: Settings): F[GamePlay[F, Guess, GuessResult]]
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
  def make[F[_]: FlatMap, Settings, Context, Guess, GuessResult](
      gameContextBuilder: GameContextBuilder[F, Settings, Context],
      gamePlayBuilder: GamePlayBuilder[F, Context, Guess, GuessResult]): GameService[F, Settings, Guess, GuessResult] = new GameService[F, Settings, Guess, GuessResult] {
    def createGame(gameSettings: Settings): F[GamePlay[F, Guess, GuessResult]] =
      gameContextBuilder.buildContext(gameSettings) >>= gamePlayBuilder.buildGamePlay
  }
}