package game.number.apps.distributed.server

import cats.{Applicative, FlatMap, Monad}
import cats.data.{Kleisli, StateT}
import cats.effect.kernel.Ref
import cats.effect.{IO, IOApp}
import cats.mtl.Stateful
import com.comcast.ip4s.IpLiteralSyntax
import org.http4s.ember.server.EmberServerBuilder
import org.http4s.implicits.http4sKleisliResponseSyntaxOptionT
import cats.implicits._
import engine.core.domain.{GameStatus, result}
import engine.core.services.{GamePlay, GameService, GameSettings}
import engine.feedback.domain.result.GuessResultWithFeedback
import engine.core.services.GamePlay.GamePlayState
import game.common.distributed.server.{GuessGameApiRoutes, Server}
import game.common.distributed.server.service.ServerGuessGameApi
import game.number.GuessNumberGame
import io.circe.{Decoder, Encoder}
import org.http4s.{HttpApp, Request, Response}
import org.http4s.server.Server
import game.number.apps.distributed.game_specific_codecs._

object ServerApp extends IOApp.Simple {
  def run: IO[Unit] =
    // program(GuessNumberGame.service[IO])
    // programResource(GuessNumberGame.service[IO]).flatMap { _.useForever }
    GuessNumberGame.serviceWithValidationF[IO]
      .map(service => Server.programResource(service))
      .flatMap(_.useForever)
}