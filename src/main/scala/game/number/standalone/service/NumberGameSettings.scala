package game.number.standalone.service

import cats.implicits._
import cats.effect._
import cats.effect.std.Console
import game.number.standalone.model.domain.GuessNumberGameSettings
import engine.service.core.GameSettings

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
// TODO Потом, когда сделаешь отдельную игру, ты сможешь назвать это как-то попроще (просто GameSettings?)
// Эта штука не принадлежит ни одной из реализаций. Это конкретные сеттинги для конкретной игры.
//object NumberGameSettings {
//  def make[F[_]: Sync: Console]: GameSettings[F, GuessNumberGameSettings] = new GameSettings[F, GuessNumberGameSettings] {
//    def getSettings: F[GuessNumberGameSettings] =
//      for {
//        _ <- Console[F].print("Enter min number: ")
//        minNumber <- Console[F].readLine.map(_.toInt)
//
//        _ <- Console[F].print("Enter max number: ")
//        maxNumber <- Console[F].readLine.map(_.toInt)
//      } yield GuessNumberGameSettings(minNumber, maxNumber)
//  }
//}