package client.service

import cats._
import cats.implicits._
import cats.effect._
import cats.effect.implicits._
import cats.data.StateT
import client.model.domain.GameSettings

trait GameSettingsProvider[F[_], A] {
  private type GameSettings = A
  val gameSettingsProvider: Service

  trait Service {
    def getSettings(): F[A]
  }
}

// 1. Мне тут просто нужно возвращать сеттинги Безо всяких монад. Обычный сервис
// 2. Один сеттинг — количество попыток, можно сделать скрытым
// 3. Также можно, и нужно разделить сеттинги. У тебя есть сеттинги общие (это количество раундов в данном случае)
// и есть Settings которые на рауд игры. По идее ты можешь сделать повторы (Wanna play more?) и соотвественно
// common settings у тебя сохраняются, а все остальные у тебя каждый раз меняются (интервал между загадываемыми числами)

//object GameSettingsProvider {
//  type GameSettingsOp[A] = StateT[IO, GameSettingsState, A]
//}

trait LiveGameSettingsProvider extends GameSettingsProvider[IO, GameSettings] {
  def readInputData: IO[GameSettings] =
    for {
      _ <- IO.print("Enter min number: ")
      minNumber <- IO.readLine.map(_.toInt)

      _ <- IO.print("Enter max number: ")
      maxNumber <- IO.readLine.map(_.toInt)
    } yield GameSettings(minNumber, maxNumber)

  val gameSettingsProvider: Service = new Service {
    override def getSettings(): IO[GameSettings] =
      readInputData
  }
}

