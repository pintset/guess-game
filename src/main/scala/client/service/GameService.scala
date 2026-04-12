package client.service

import cats._
import cats.implicits._
import cats.syntax._
import cats.data._
import cats.effect._
import cats.effect.syntax._
import cats.effect.implicits._
import client.model.domain
import client.model.domain.GameId
import client.service.GamePlayService.{GamePlayOp, GamePlayState}
import client.service.GameSecretGenerator.GameSecretGeneratorOp
import client.service.GameService.{GameServiceOp, GamesState}

import java.util.UUID
import scala.util.Random

// A – GameSettings
trait GameService[F[_], A] {
  // TODO Разобраться почему не работает подстановка. Работала
  // В книге про это было
  private type GameSettings = A

  val gameService: Service

  trait Service {
    // TODO
    // Тут нужно через ридер я думаю
    // Т.е. сеттингс провайдер может не в стейт писать, в возаращать некоторый тип A
    // И этот тип A с сеттингами нужно будет передавать сюда
    // Другое дело что не все игры могут иметь какие-то сеттинги
    // Нужно подумать.
    // И ещё посмотри у Volpe, что лучше делать имплиситами, а что нет.
    def createGame(gameSettings: GameSettings): F[GamePlayService[F, Int]]
  }
}

//trait GameService[G] {
//  val gameService: Service
//
//  trait Service {
//    def createGame(minNumber: G, maxNumber: G): GameServiceOp[GamePlayService[GameServiceOp, G]]
//  }
//}

object GameService {
  case class GamesState(games: Map[GameId, GamePlayState[Int]]) {
    // TODO Denis. У меня по идее гарантрованно должен быть Game
    // Без option. Т.е. по логике он был создан!!!
    def getGame(gameId: GameId): GamePlayState[Int] =
      games(gameId)

//    def getGame(gameId: GameId): Option[GamePlayState] =
//      games.get(gameId)

    def updateGame(gameId: GameId, game: GamePlayState[Int]): GamesState =
      GamesState(games.updated(gameId, game))
  }

  object GamesState {
    def empty = GamesState(Map.empty)
  }

  // type GameServiceOp[A] = State[GamesState, A]
  type GameServiceOp[A] = StateT[IO, GamesState, A]
}

trait LiveGameService extends GameService[GameServiceOp, domain.GameSettings] {
  implicit val secretGenerator: GameSecretGenerator[GameSecretGeneratorOp, Int]

  override val gameService: Service = new Service {
//    def zoom[A](id: GameId): State[GamePlayState, A] => State[GamesState, A] =
//      localStateOp => State { global =>
//        val local = global.getGame(id)
//        val (nextLocal, result) = localStateOp.run(local).value
//        (global.updateGame(id, nextLocal), result)
//      }

//    def lift[A](id: GameId): GamePlayOp[A] => GameServiceOp[A] = {
//      gamePlayOp => State { gamesState =>
//        val local = gamesState.getGame(id)
//        val (nextLocalState, result) = gamePlayOp.run(local).value
//        (gamesState.updateGame(id, nextLocalState), result)
//      }
//    }

    def lift[A](id: GameId): GamePlayOp[Int, A] => GameServiceOp[A] =
      gamePlayOp => StateT { (gamesState: GamesState) =>
        val local = gamesState.getGame(id)
        val (nextLocalState, result) = gamePlayOp.run(local).value
        IO.pure((gamesState.updateGame(id, nextLocalState), result))
      }

    // TODO Denis. Добавить IO
    // Твоя первая реализация тут была без трансформера. Это тоже норм, это не страшно.
    // Но привыкай использовать трансформеры.
    override def createGame(gameSettings: domain.GameSettings): GameServiceOp[GamePlayService[GameServiceOp, Int]] = {
      for {
        gameId <- StateT.liftF(IO(GameId(UUID.randomUUID())))
        answer <- StateT.liftF(secretGenerator.generateSecret().run(gameSettings))

        _ <- StateT.modify[IO, GamesState] { gamesState =>
          // Number of attempts 5 - 1. Так проверка идет после первого хода
          // Т.е. получается что как минимум одна попытка сделать один ход всегда существует
          val initialState = GamePlayState(4, List.empty, answer)
          gamesState.updateGame(gameId, initialState)
        }
      } yield new GamePlayService[GameServiceOp, Int] {
        private val service = new LiveGamePlayService[Int]
        override def guess(number: Int): GameServiceOp[domain.GuessResult] = {
          // Можно наверное просто тут потом в IO завернуть
          lift(gameId)(service.guess(number))
        }
      }
    }
  }
}