package client.service

import cats._
import cats.implicits._
import cats.data.{Reader, ReaderT}
import cats.effect._
import cats.effect.implicits._
import cats.mtl.Ask
import client.model.domain
import client.model.domain.GameSettings

import scala.util.Random

//trait GameSecretGenerator[F[_], A] {
//  def generateSecret(): F[A]
//}
//
//object GameSecretGenerator {
//  type GameSecretGeneratorOp[A] = ReaderT[IO, GameSettings, A]
//}
//
//// Bound to model game settings. Also game specific
//// GameSettings are bound to Guess (Int) in this particular case
//class LiveGameSecretGenerator[F[_]: Ask[*[_], GameSettings]: Sync] extends GameSecretGenerator[F, Int] {
//  override def generateSecret(): F[Int] =
//    for {
//      settings <- Ask[F, GameSettings].ask
//      answer <- Sync[F].delay(Random.between(settings.minNumber, settings.maxNumber + 1))
//    } yield answer
//}

trait GameSecretGenerator[F[_], A, B] {
  type Guess = A
  type Settings = B

  // В качестве настроек потом можно передать пути к файлам, где хранятся слова
  // Или сами прочитанные слова в виде коллекций тоже можно
  def generateSecret(settings: Settings): F[Guess]
}

object NumberSecretGenerator {
  def make[F[_]: Sync]: GameSecretGenerator[F, Int, GameSettings] = new GameSecretGenerator[F, Int, GameSettings] {
    override def generateSecret(settings: Settings): F[Guess] =
      Sync[F].delay(Random.between(settings.minNumber, settings.maxNumber + 1))
  }
}