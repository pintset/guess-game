package client.service

import cats._
import cats.implicits._
import cats.data.{Reader, ReaderT}
import cats.effect._
import cats.effect.implicits._
import client.model.domain
import client.model.domain.GameSettings
import client.service.GameSecretGenerator.GameSecretGeneratorOp

import scala.util.Random

//trait GameSecretGenerator[F[_], A] {
//  val gameSecretGenerator: Service
//
//  trait Service {
//    def generateSecret(): F[A]
//  }
//}
//
//object GameSecretGenerator {
//  type GameSecretGeneratorOp[A] = Reader[(Int, Int), IO[A]]
//}
//
////ReaderT.ask { (minNumber, maxNumber) =>
////  IO(Random.between(minNumber, maxNumber + 1))
////}
//
//trait LiveGameSecretGenerator extends GameSecretGenerator[GameSecretGeneratorOp, Int] {
//  val gameSecretGenerator = new Service {
//    override def generateSecret(): GameSecretGeneratorOp[Int] = Reader { case (minNumber, maxNumber) =>
//      IO(Random.between(minNumber, maxNumber + 1))
//    }
//  }
//}

//trait GameSecretGenerator[F[_], A] {
//  def generateSecret(): F[A]
//}
//
//object GameSecretGenerator {
//  type GameSecretGeneratorOp[A] = Reader[(Int, Int), IO[A]]
//}
//
//trait LiveGameSecretGenerator extends GameSecretGenerator[GameSecretGeneratorOp, Int] {
//  override def generateSecret(): GameSecretGeneratorOp[Int] = Reader { case (minNumber, maxNumber) =>
//    IO(Random.between(minNumber, maxNumber + 1))
//  }
//}

trait GameSecretGenerator[F[_], A] {
  def generateSecret(): F[A]
}

object GameSecretGenerator {
  type GameSecretGeneratorOp[A] = ReaderT[IO, GameSettings, A]
}

trait LiveGameSecretGenerator extends GameSecretGenerator[GameSecretGeneratorOp, Int] {
  override def generateSecret(): GameSecretGeneratorOp[Int] =
    for {
      settings <- ReaderT.ask[IO, GameSettings]
      answer <- ReaderT.liftF(IO(Random.between(settings.minNumber, settings.maxNumber + 1)))
    } yield answer
}