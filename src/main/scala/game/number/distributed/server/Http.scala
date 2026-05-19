package game.number.distributed.server

import cats._
import cats.implicits._
import cats.effect._
import cats.effect.implicits._
import io.circe.{Decoder, Encoder}
import org.http4s.HttpRoutes
import org.http4s.dsl.Http4sDsl

//object Http {
//  def apply[F[_]: Concurrent, A: Encoder: Decoder](gameServer: GameServer[F, A]): HttpRoutes[F] = {
//    val dsl = new Http4sDsl[F] {}
//    import dsl._
//
//    HttpRoutes.of[F] {
//      case req @ POST -> Root / "guess" =>
//        req
//          .as[Guess[A]]
//          .flatMap { guess =>
//            gameServer
//              .guess(guess.gameId, guess.guess)
//              .flatMap(_.fold(NotFound(GameNotFound(guess.gameId)))(Ok(_)))
//          }
//
//      case req @ POST -> Root / "start" =>
//        req
//          .as[NewGame[A]]
//          .flatMap { newGame => gameServer.start(newGame.attemptCount) }
//          .flatMap(Created(_))
//    }
//  }
//}
