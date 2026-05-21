package game.number.distributed.server

import cats.effect.kernel.Concurrent
import cats.effect.{Async, IO, IOApp, Sync}
import cats.mtl.Stateful
import com.comcast.ip4s.IpLiteralSyntax
import org.http4s.ember.server.EmberServerBuilder
import org.http4s.implicits.http4sKleisliResponseSyntaxOptionT
import cats.implicits._
import engine.core.domain
import engine.service.core.GameSession.GameSessionState
import game.number.distributed.server.HttpWithFeedback.Feedback
import game.number.distributed.server.service.StatefulRef
import io.circe.{Decoder, Encoder}
import org.http4s.HttpApp
import org.http4s.server.websocket.WebSocketBuilder2

object ServerApp extends IOApp.Simple {
//  def httpApp[F[_]: Async: Stateful[*[_], GameSessionState[GameAppQueues[F, Int, domain.GuessResult[Int]]]]]: HttpApp[F] =
//    Http.make.orNotFound
//
//  def program[F[_]: Async]: F[Nothing] =
//    StatefulRef.of[F, GameSessionState[GameAppQueues[F, Int, domain.GuessResult[Int]]]](GameSessionState.empty)
//      .flatMap[Nothing] { implicit stateful =>
//        EmberServerBuilder
//          .default[F]
//          .withHost(host"localhost")
//          .withPort(port"9001")
//          .withMaxConnections(1000)
//          .withHttpApp(httpApp[F])
//          // .withHttpWebSocketApp(httpApp(gameServer))
//          .build
//          .useForever
//      }

  def httpApp[F[_]: Async: Stateful[*[_], GameSessionState[GameAppQueues[F, Int, Feedback]]]]: HttpApp[F] =
    HttpWithFeedback.make.orNotFound

  def program[F[_]: Async]: F[Nothing] =
    StatefulRef.of[F, GameSessionState[GameAppQueues[F, Int, Feedback]]](GameSessionState.empty)
      .flatMap[Nothing] { implicit stateful =>
        EmberServerBuilder
          .default[F]
          .withHost(host"localhost")
          .withPort(port"9001")
          .withMaxConnections(1000)
          .withHttpApp(httpApp[F])
          // .withHttpWebSocketApp(httpApp(gameServer))
          .build
          .useForever
      }

  def run: IO[Unit] =
    program[IO]
}
