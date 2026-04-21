package client.service

import cats._
import cats.implicits._
import cats.effect._
import cats.effect.implicits._
import cats.data.StateT
import cats.effect.std.Console
import client.model.domain.GameSettings

trait GameSettingsProvider[F[_], A] {
  private type GameSettings = A
  def getSettings: F[GameSettings]
}

// 1. Мне тут просто нужно возвращать сеттинги Безо всяких монад. Обычный сервис
// 2. Один сеттинг — количество попыток, можно сделать скрытым
// 3. Также можно, и нужно разделить сеттинги. У тебя есть сеттинги общие (это количество раундов в данном случае)
// и есть Settings которые на рауд игры. По идее ты можешь сделать повторы (Wanna play more?) и соотвественно
// common settings у тебя сохраняются, а все остальные у тебя каждый раз меняются (интервал между загадываемыми числами)

//object GameSettingsProvider {
//  type GameSettingsOp[A] = StateT[IO, GameSettingsState, A]
//}

// TODO Replace Console with Terminal? Don't think so. Think about it
// Game Settings are fixed in here
// It's a game dedicated implementation
class LiveGameSettingsProvider[F[_]: Sync: Console] extends GameSettingsProvider[F, GameSettings] {
  override def getSettings: F[GameSettings] =
    for {
      _ <- Console[F].print("Enter min number: ")
      minNumber <- Console[F].readLine.map(_.toInt)

      _ <- Console[F].print("Enter max number: ")
      maxNumber <- Console[F].readLine.map(_.toInt)
    } yield GameSettings(minNumber, maxNumber)
}