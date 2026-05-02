package engine.service.core

import cats._
import cats.effect._
import cats.implicits._
import cats.mtl._
import engine.Syntax.StatefulOps
import engine.core.domain.GameId
import engine.core.helper.HasAnswer
import engine.service.core.GamePlay.GamePlayState

import java.util.UUID

// TODO По сути это factory в виде trait для GamePlay?
// TODO Или всё такие тот момент что тут есть GameSessions (GameSessionState) делает это чем-то другим?
trait GameSession[F[_], A, B] {
  type Settings = A
  type Guess = B

  def create(gameSettings: A): F[GamePlay[F, B]]
}

// Сделать две реализации. Для клиента и для сервера в рамках стейта. Т.е. одна реализация создаст, а вторая реализация
// будет читать. А общаться, вместо HttpClient, они могут через оперативную память — через стейт.
// А потом я смогу их запустить в параллель с помощью IO.
// Но пока можно сделать простую реализацию. Всё в одном. Или точнее, это будет СЕРВЕРНАЯ реализация (т.к. содержит ответ)
// А клиентская реализация должна принять серверную внутрь, и просто запросить создание. Это если я хочу делать не в параллель
// Она по сути будет пустая — делегировать выполнение серверной части. Её задача — передать сеттинги с клиентской стороны — и всё
// И потом возвращать айдишку от сервера.
object GameSession {
  // GameSessionState ниже тоже относится к серверу. Или к серверу и клиенту, который будет отвечать за несколько
  // игр одновременно. Это на случай если я буду писать такой клиент, который именно будет позволять играть
  // за несколько игроков, выбирая поочередно чей ход происходит.
  // A = GamePlayState
  case class GameSessionState[+A](gameStates: Map[GameId, A]) {
    // TODO Реализовать обработку ошибок здесь
    // Здесь будет не Option, Здесь будет F который будет падать запрограммированной ошибкой
    def getGame(gameId: GameId): A =
      gameStates(gameId)

    // A = GamePlayState
    def updateGame[B >: A](gameId: GameId, gameState: B): GameSessionState[B] =
      GameSessionState(gameStates.updated(gameId, gameState))
  }

  object GameSessionState {
    def empty = GameSessionState(Map.empty)
  }

  // TODO: После того как игра закончилась, нужно будет сделать так чтобы сессия удалялась (Resource?)
  // Ниже чисто серверная реализация
  // А если это чисто серверная реализация, то я по идее могу её сделать полностью частной. Частной в смысле как для сервера
  // Т.е. я могу использовать здесь напрямую нужные мне типы по идее. Но можно пойти в общем смысле для начала
  // И нужен ли мне здесь как стейтфул? Нужен, если я хочу потом сделать подмену реализации
  // Мой GameService, получается, был серверным. Но он для клиента будет другим. Короче, надо подумать  :).
  // По сути я пишу тут GameService. Мапка мне понадоиться именно на серверной части, когда там будет приходить ход и gameId
  // Мне нужно будет достать соотвествующий сервис (актор, по сути стейт с набором одинаковых функций, т.к. они статичны)
  // и выполнить на нём операцию guess. Реально — ты можешь мыслить тут в акторах. В ООП отличаются только данные, функции
  // у всех инстансов одинаковые. Тебе данные в мапке (ответ) отдельно хранить смысла нет. Храня ссылку на класс GamePlay
  // ты и хранишь ссылку на стейт игры связанной с GameId.
  def make[F[_]: Sync: Tell[*[_], Guess]: Stateful[*[_], GameSessionState[GamePlayState[Guess]]], Guess, Settings](
      secretGenerator: GameSecretGenerator[F, Guess, Settings],
      gamePlayFactory: GameId => GamePlay[F, Guess]): GameSession[F, Settings, Guess] =
    gameSettings =>
      for {
        // TODO Сделать GameId произвольным ID? Чтобы можно было менять? В целом, это не обязательно
        gameId <- Sync[F].delay(GameId(UUID.randomUUID()))
        answer <- secretGenerator.generateSecret(gameSettings)
        _ <- Tell[F, Guess].tell(answer)

        _ <- Stateful[F, GameSessionState[GamePlayState[Guess]]].modify { gameSessionState =>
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

          gameSessionState.updateGame(gameId, GamePlayState.initial)
        }

        // TODO Важен порядок. Тут по хорошему нужно answer передать напрямую. Пусть пока так. Подумать
        // Порядок важен потому что ответ (answer, т.е. tell выше) должен быть пушнут до того как будет
        // вызвано factory. Потому что от этого параметра зависит создание GamePlayService'а.
        // Перенес вызов напрямую вниз
      } yield gamePlayFactory(gameId)

  // TODO Подумай. Может его есть мысл объединить с GamePlay.make (который находится в GamePlay.scala)
  // TODO И в целом, у тебя тут много factory. GameSession – это тоже GamePlay factory. Тут надо подумать
  // TODO Получилось слишком сложно
  // HasAnswer в требованиях к F опять же говорит о том что это серверная часть
  def gamePlayFactory[F[_]: Monad: Stateful[*[_], GameSessionState[GamePlayState[Guess]]]: HasAnswer[*[_], Guess], Guess: Eq](gameId: GameId): GamePlay[F, Guess] = {
    implicit val gamePlayState: Stateful[F, GamePlayState[Guess]] =
      Stateful[F, GameSessionState[GamePlayState[Guess]]].zoom(_.getGame(gameId)) { (gamesState, gamePlayState) =>
        gamesState.updateGame(gameId, gamePlayState)
      }

    GamePlay.make
  }
}

// Когда то был GameService, который заменен на GameSession и вот такая реализация для createGame
//     gameSession.create(gameSettings)
//       .map(gamePlayServiceFactory)