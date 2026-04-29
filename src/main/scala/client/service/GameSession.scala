package client.service

import cats._
import cats.implicits._
import cats.effect._
import cats.effect.implicits._
import cats.mtl.{Stateful, Tell}
import client.model.domain.{GameId, GameSettings}

import java.util.UUID

//trait GameService[F[_], A, B] {
//  // TODO Разобраться почему не работает подстановка. Работала
//  // В книге про это было
//  private type GameSettings = A
//  private type Guess = B
//
//  // TODO
//  // Тут нужно через ридер я думаю
//  // Т.е. сеттингс провайдер может не в стейт писать, в возаращать некоторый тип A
//  // И этот тип A с сеттингами нужно будет передавать сюда
//  // Другое дело что не все игры могут иметь какие-то сеттинги
//  def createGame(gameSettings: GameSettings): F[GamePlayService[F, Guess]]
//}

trait GameSession[F[_], A] {
  def create(gameSettings: A): F[GameId]
}

// Сделать две реализации. Для клиента и для сервера в рамках стейта. Т.е. одна реализация создаст, а вторая реализация
// будет читать. А общаться, вместо HttpClient, они могут через оперативную память — через стейт.
// А потом я смогу их запустить в параллель с помощью IO.
// Но пока можно сделать простую реализацию. Всё в одном. Или точнее, это будет СЕРВЕРНАЯ реализация (т.к. содержит ответ)
// А клиентская реализация должна принять серверную внутрь, и просто запросить создание. Это если я хочу делать не в параллель
// Она по сути будет пустая — делегировать выполнение серверной части. Её задача — передать сеттинги с клиентской стороны — и всё
// И потом возвращать айдишку от сервера.
object GameSession {
  // GamesState ниже тоже относится к серверу. Или к серверу и клиенту, который будет отвечать за несколько
  // игр одновременно. Это на случай если я буду писать такой клиент, который именно будет позволять играть
  // за несколько игроков, выбирая поочередно чей ход происходит.
  // A = GamePlayState
  case class GamesState[+A](games: Map[GameId, A]) {
    // TODO Denis. У меня по идее гарантированно должен быть Game
    // Без option. Т.е. по логике он был создан!!!
    def getGame(gameId: GameId): A =
      games(gameId)

    // A = GamePlayState
    def updateGame[B >: A](gameId: GameId, game: B): GamesState[B] =
      GamesState(games.updated(gameId, game))
  }

  object GamesState {
    def empty = GamesState(Map.empty)
  }

  // TODO: После того как игра закончилась, нужно будет сделать так чтобы сессия удалялась (Resource?)
  // Ниже чисто серверная реализация
  // А если это чисто серверная реализация, то я по идее могу её сделать полностью частной. Частной в смысле как для сервера
  // Т.е. я могу использовать здесь напрямую нужные мне типы по идее. Но можно пойти в общем смысле для начала
  // И нужен ли мне здесь как стейтфул? Нужен, если я хочу потом сделать подмену реализации
  def make[F[_]: Sync: Tell[*[_], Guess]: Stateful[*[_], GamesState[GamePlayState[Guess]]], Guess, Settings](
    secretGenerator: GameSecretGenerator[F, Guess, Settings],
    initialGamePlayState: GamePlayState[Guess]): GameSession[F, Settings] =

    gameSettings =>
      for {
        gameId <- Sync[F].delay(GameId(UUID.randomUUID()))

        answer <- secretGenerator.generateSecret(gameSettings)
        _ <- Tell[F, Guess].tell(answer)

        _ <- Stateful[F, GamesState[GamePlayState[Guess]]].modify { gamesState =>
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

          // gamesState.updateGame(gameId, gamePlayState.initial)
          gamesState.updateGame(gameId, initialGamePlayState)
        }
      } yield gameId
}