package client.service

import cats._
import cats.implicits._

import cats.effect._
import cats.effect.implicits._

import cats.data.StateT
import client.service.GameSettingsProvider.{GameSettingsState, GameSettingsOp}

trait GameSettingsProvider {
  val gameSettingsProvider: Service

  trait Service {
    def getSettings(): GameSettingsOp[GameSettingsState]
  }
}

object GameSettingsProvider {
  case class GameSettingsState(minNumber: Int, maxNumber: Int)

  object GameSettingsState {
    val default = GameSettingsState(0, 50)
  }

  type GameSettingsOp[A] = StateT[IO, GameSettingsState, A]
}

trait LiveGameSettingsProvider extends GameSettingsProvider {
  def readInputData: IO[GameSettingsState] =
    for {
      _ <- IO.print("Enter min number: ")
      minNumber <- IO.readLine.map(_.toInt)

      _ <- IO.print("Enter max number: ")
      maxNumber <- IO.readLine.map(_.toInt)
    } yield GameSettingsState(minNumber, maxNumber)

  val gameSettingsProvider: Service = new Service {
    override def getSettings(): GameSettingsOp[GameSettingsState] =
      StateT
        .modifyF[IO, GameSettingsState](_ => readInputData)
        .inspect(identity)
  }
}

