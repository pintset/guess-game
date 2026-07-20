package game.wordle.distributed.server

import cats.effect.implicits.genConcurrentOps_
import cats.effect.{Async, IO, IOApp}
import com.comcast.ip4s.IpLiteralSyntax
import org.http4s.ember.server.EmberServerBuilder
import org.http4s.implicits.http4sKleisliResponseSyntaxOptionT
import cats.implicits._
import engine.core.{StatefulRef, domain}
import engine.feedback.domain.GuessResultWithFeedback
import engine.service.core
import engine.service.core.GameSession.GameSessionState
import engine.service.core.GamePlay
import game.number.distributed.server.Http
import game.number.distributed.server.service.{SecretGeneratorFactory, ServerGameServiceFactory}
import game.wordle.standalone.service.{WordlyGameGuessAnalyzer, WordlyGameSecretGenerator, Words}
import org.http4s.HttpApp
import org.http4s.circe.CirceEntityCodec._
import io.circe.generic.auto._

object ServerApp extends IOApp.Simple {
  // Тут меняется тип (Int => String), и фидбек
  // type ServerState[F[_]] = GameSessionState[GamePlay[F, Int, GuessResultWithFeedback[domain.GuessResult[Int], Option[GuessNumberGameFeedback]]]]
  type ServerState[F[_]] = GameSessionState[GamePlay[F, String, GuessResultWithFeedback[domain.GuessResult[String], List[String]]]]

  // TODO Try to simplify?
  object WordleGameSecretGeneratorFactory {
    def make[F[_]: Async]: F[SecretGeneratorFactory[F, Unit, String]] =
      Words.make[F].map(WordlyGameSecretGenerator.make[F]).memoize.map { secretGeneratorF =>
        secretGeneratorF.map { secretGenerator =>
          new SecretGeneratorFactory[F, Unit, String] {
            def createSecretGenerator(settings: Unit): core.GameSecretGenerator[F, String] = secretGenerator
          }
        }
      }.flatten
  }

  def httpAppF[F[_]: Async]: F[HttpApp[F]] =
    (StatefulRef.of[F, ServerState[F]](GameSessionState.empty), WordleGameSecretGeneratorFactory.make).mapN { (serverState, secretGeneratorFactory) =>
      val gameServiceFactory =
        ServerGameServiceFactory.make(secretGeneratorFactory, WordlyGameGuessAnalyzer.make)

      implicit val state = serverState
      Http.make(gameServiceFactory).orNotFound
    }

  def program[F[_]: Async]: F[Nothing] =
    httpAppF[F].flatMap[Nothing] { httpApp =>
      EmberServerBuilder
        .default[F]
        .withHost(host"localhost")
        .withPort(port"9001")
        .withMaxConnections(1000)
        .withHttpApp(httpApp)
        // .withHttpWebSocketApp(httpApp(gameServer))
        .build
        .useForever
    }

  def run: IO[Unit] =
    program[IO]
}
