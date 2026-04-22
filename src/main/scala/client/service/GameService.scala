package client.service

import cats._
import cats.implicits._
import cats.syntax._
import cats.data._
import cats.effect._
import cats.effect.syntax._
import cats.effect.implicits._
import cats.mtl.{Ask, Stateful, Tell}
import client.model.domain
import client.model.domain.{GameId, GuessFeedback}
import client.service.GamePlayService.{GamePlayOp, GamePlayState}
import client.service.GameSecretGenerator.GameSecretGeneratorOp
import client.service.GameService.{GameServiceOp, GamesState}
import client.app.Syntax._

import java.util.UUID
import scala.util.Random

trait GameService[F[_], A, B] {
  // TODO Разобраться почему не работает подстановка. Работала
  // В книге про это было
  private type GameSettings = A
  private type Guess = B

  // TODO
  // Тут нужно через ридер я думаю
  // Т.е. сеттингс провайдер может не в стейт писать, в возаращать некоторый тип A
  // И этот тип A с сеттингами нужно будет передавать сюда
  // Другое дело что не все игры могут иметь какие-то сеттинги
  // Нужно подумать.
  // И ещё посмотри у Volpe, что лучше делать имплиситами, а что нет.

  // Ещё интересный момент в том, что GameSettings буквально может быть любым
  // Он не имеет значения. Это некоторый произвольный тип, который выпускает сервис
  // GameSettings provider, и который поступает на вход сюда.
  // В этом смысле это может быть что угодно, просто сеттингс провайдер это по сути
  // функция до данной функции. Они образуют пайплайн в этом смысле
  // getSettings >> createGame
  def createGame(gameSettings: GameSettings): F[GamePlayService[F, Guess]]
}

//trait GameService[G] {
//  val gameService: Service
//
//  trait Service {
//    def createGame(minNumber: G, maxNumber: G): GameServiceOp[GamePlayService[GameServiceOp, G]]
//  }
//}

//object GameService {
//  case class GamesState(games: Map[GameId, GamePlayState[Int]]) {
//    // TODO Denis. У меня по идее гарантрованно должен быть Game
//    // Без option. Т.е. по логике он был создан!!!
//    def getGame(gameId: GameId): GamePlayState[Int] =
//      games(gameId)
//
////    def getGame(gameId: GameId): Option[GamePlayState] =
////      games.get(gameId)
//
//    def updateGame(gameId: GameId, game: GamePlayState[Int]): GamesState =
//      GamesState(games.updated(gameId, game))
//  }
//
//  object GamesState {
//    def empty = GamesState(Map.empty)
//  }
//
//  // type GameServiceOp[A] = State[GamesState, A]
//  type GameServiceOp[A] = StateT[IO, GamesState, A]
//}

//object GameService {
//  case class GamesState(games: Map[GameId, GamePlayState[Int]]) {
//    // TODO Denis. У меня по идее гарантрованно должен быть Game
//    // Без option. Т.е. по логике он был создан!!!
//    def getGame(gameId: GameId): GamePlayState[Int] =
//      games(gameId)
//
//    //    def getGame(gameId: GameId): Option[GamePlayState] =
//    //      games.get(gameId)
//
//    // type Guess = A
//    def updateGame[A](gameId: GameId, game: GamePlayState[A]): GamesState =
//      GamesState(games.updated(gameId, game))
//  }
//
//  object GamesState {
//    def empty = GamesState(Map.empty)
//  }
//
//  // type GameServiceOp[A] = State[GamesState, A]
//  type GameServiceOp[A] = StateT[IO, GamesState, A]
//}

object GameService {
  case class GamesState[A](games: Map[GameId, GamePlayState[A]]) {
    // TODO Denis. У меня по идее гарантрованно должен быть Game
    // Без option. Т.е. по логике он был создан!!!
    def getGame(gameId: GameId): GamePlayState[A] =
      games(gameId)

    //    def getGame(gameId: GameId): Option[GamePlayState] =
    //      games.get(gameId)

    // type Guess = A
    def updateGame(gameId: GameId, game: GamePlayState[A]): GamesState[A] =
      GamesState(games.updated(gameId, game))
  }

  object GamesState {
    def empty = GamesState(Map.empty)
  }

  // type GameServiceOp[A] = State[GamesState, A]
  type GameServiceOp[Guess, A] = StateT[IO, GamesState[Guess], A]
}

//trait LiveGameService extends GameService[GameServiceOp, domain.GameSettings] {
//  implicit val secretGenerator: GameSecretGenerator[GameSecretGeneratorOp, Int]
//
//  override val gameService: Service = new Service {
////    def zoom[A](id: GameId): State[GamePlayState, A] => State[GamesState, A] =
////      localStateOp => State { global =>
////        val local = global.getGame(id)
////        val (nextLocal, result) = localStateOp.run(local).value
////        (global.updateGame(id, nextLocal), result)
////      }
//
////    def lift[A](id: GameId): GamePlayOp[A] => GameServiceOp[A] = {
////      gamePlayOp => State { gamesState =>
////        val local = gamesState.getGame(id)
////        val (nextLocalState, result) = gamePlayOp.run(local).value
////        (gamesState.updateGame(id, nextLocalState), result)
////      }
////    }
//
//    def lift[A](id: GameId): GamePlayOp[Int, A] => GameServiceOp[A] =
//      gamePlayOp => StateT { (gamesState: GamesState) =>
//        val local = gamesState.getGame(id)
//        val (nextLocalState, result) = gamePlayOp.run(local).value
//        IO.pure((gamesState.updateGame(id, nextLocalState), result))
//      }
//
//    // TODO Denis. Добавить IO
//    // Твоя первая реализация тут была без трансформера. Это тоже норм, это не страшно.
//    // Но привыкай использовать трансформеры.
//    override def createGame(gameSettings: domain.GameSettings): GameServiceOp[GamePlayService[GameServiceOp, Int]] = {
//      for {
//        gameId <- StateT.liftF(IO(GameId(UUID.randomUUID())))
//        answer <- StateT.liftF(secretGenerator.generateSecret().run(gameSettings))
//
//        _ <- StateT.modify[IO, GamesState] { gamesState =>
//          // Number of attempts 5 - 1. Так проверка идет после первого хода
//          // Т.е. получается что как минимум одна попытка сделать один ход всегда существует
//          val initialState = GamePlayState(4, List.empty, answer)
//          gamesState.updateGame(gameId, initialState)
//        }
//      } yield new GamePlayService[GameServiceOp, Int] {
//        private val service = new LiveGamePlayService[Int]
//        override def guess(number: Int): GameServiceOp[domain.GuessResult] = {
//          // Можно наверное просто тут потом в IO завернуть
//          lift(gameId)(service.guess(number))
//        }
//      }
//    }
//  }
//}

// TODO Сеттинги тут подаются параметром (в createGame), но они у нас есть в стейте
// Это нужно переделать
class LiveGameService[F[_]: Sync: Tell[*[_], Guess]: Ask[*[_], Guess], GameSettings, Guess: Eq](
  val secretGenerator: GameSecretGenerator[F, Guess],
  val guessFeedbackProvider: GuessFeedbackProvider[F, Guess])(
  implicit val  F: Stateful[F, GamesState[Guess]]
) extends GameService[F, GameSettings, Guess] {

  override def createGame(gameSettings: GameSettings): F[GamePlayService[F, Guess]] =
    for {
      gameId <- Sync[F].delay(GameId(UUID.randomUUID()))
      answer <- secretGenerator.generateSecret()
      _ <- Tell[F, Guess].tell(answer)
      // _ <- Stateful.set(answer)

      _ <- F.modify { gamesState =>
        // Number of attempts 5 - 1. Так проверка идет после первого хода
        // Т.е. получается что как минимум одна попытка сделать один ход всегда существует
        val initialState: GamePlayState[Guess] = GamePlayState(4, List.empty)
        gamesState.updateGame(gameId, initialState)
      }
    } yield {
      // TODO: Подумать насчёт фабрики: которая будет получать (gameId, answer) на вход и порождать GamePlay

      // 1. Создаём кор сервис
      implicit val gamePlayState: Stateful[F, GamePlayState[Guess]] =
        F.zoom(_.getGame(gameId)) { (gamesState, gamePlayState) =>
          gamesState.updateGame(gameId, gamePlayState)
        }

      val coreGamePlayService = new CoreGamePlayService[F, Guess]

      // 2. Добавляем декорацию с фидбеком
      new GamePlayServiceWithFeedback[F, Guess](coreGamePlayService, guessFeedbackProvider)
    }
}