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
import client.service.GamePlayService.HasAnswer
import client.app.Syntax._
import client.service.GameSession.GamesState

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

object GamePlayServiceFactory {
  // HasAnswer в требованиях к F опять же говорит о том что это серверная часть
  // TODO Также идёт замена Stateful[*[_], GamesState[GamePlayState[Guess]]] на Stateful[*[_], GamesState[GamePlayState[Guess]]]
  // TODO на Stateful[*[_], GamesState[ServerGamePlayState[Guess]]]. Подумать как это отрефакторить на общий тип, или как-то скрыть
  def makeServer[F[_]: Monad: Stateful[*[_], GamesState[ServerGamePlayState[Guess]]]: HasAnswer[*[_], Guess], Guess: Eq](gameId: GameId): GamePlayService[F, Guess] = {
    implicit val gamePlayState: Stateful[F, ServerGamePlayState[Guess]] =
      Stateful[F, GamesState[ServerGamePlayState[Guess]]].zoom(_.getGame(gameId)) { (gamesState, gamePlayState) =>
        gamesState.updateGame(gameId, gamePlayState)
      }

    new ServerGamePlayService[F, Guess]
  }
}

// TODO Сеттинги тут подаются параметром (в createGame), но они у нас есть в стейте
// Это нужно переделать
class LiveGameService[F[_]: Functor, Settings, Guess](
  val gameSession: GameSession[F, Settings], // Это тоже должен быть имплисит? Или GameSessionFactory/Service (.create)
  val gamePlayServiceFactory: GameId => GamePlayService[F, Guess]) extends GameService[F, Settings, Guess] {

  // 1. Get GameId. Это и есть create game
  // 2. А потом на основе GameId создать GamePlayService
  // Создание ответа нужно убрать. Его нужно инкапсулировать по сути внутрь создания GameId

  // Сейчас буквально инкапсулирует gameId и больше ничего не делает
  override def createGame(gameSettings: Settings): F[GamePlayService[F, Guess]] =
    // TODO Возможно сюда есть смысл вернуть часть стейта и хранить вместо GameId -> GamePlayState
    // TODO GameId -> GamePlayService в мапке
    // TODO Это позволит хранить GamePlayState внутри GamePlayService. Потом что сейчас у меня this как бы
    // TODO храниться извне того класса который с ним должен работать
    gameSession.create(gameSettings)
      .map(gamePlayServiceFactory)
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