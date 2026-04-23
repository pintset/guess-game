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
  def createGame(gameSettings: GameSettings): F[GamePlayService[F, Guess]]
}

object GameService {
  case class GamesState[A](games: Map[GameId, GamePlayState[A]]) {
    // TODO Denis. У меня по идее гарантрованно должен быть Game
    // Без option. Т.е. по логике он был создан!!!
    def getGame(gameId: GameId): GamePlayState[A] =
      games(gameId)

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

// TODO Сеттинги тут подаются параметром (в createGame), но они у нас есть в стейте
// Это нужно переделать
class LiveGameService[F[_]: Sync: Tell[*[_], Guess]: Ask[*[_], Guess], GameSettings, Guess: Eq](
  val secretGenerator: GameSecretGenerator[F, Guess])(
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

      new CoreGamePlayService[F, Guess]
    }
}

object GameServiceWithFeedback {
  def make[F[_]: Monad, GameSettings, Guess](
    coreGameService: GameService[F, GameSettings, Guess],
    guessFeedbackProvider: GuessFeedbackProvider[F, Guess]): GameService[F, GameSettings, Guess] = new GameService[F, GameSettings, Guess] {
    override def createGame(gameSettings: GameSettings): F[GamePlayService[F, Guess]] =
      coreGameService.createGame(gameSettings).map { coreGamePlayService =>
        new GamePlayServiceWithFeedback[F, Guess](coreGamePlayService, guessFeedbackProvider)
      }
  }
}