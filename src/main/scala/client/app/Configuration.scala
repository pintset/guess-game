package client.app

import cats.effect._
import cats.data.{ReaderT, StateT}
import client.app.config.{GameSettingsInstances, GameShowInstances, LiveGameSettingsInstances, LiveGameShowInstances}
import client.model.domain.GameSettings
import client.service.GameSecretGenerator.GameSecretGeneratorOp
import client.service.{GameSecretGenerator, GameService, GameSettingsProvider, LiveGameService, LiveGameSettingsProvider}
import client.service.GameService.{GameServiceOp, GamesState}

object Configuration {
  type Environment = GameService[GameServiceOp, GameSettings] with GameSettingsProvider[IO, GameSettings] with GameShowInstances with GameSettingsInstances

  // type MyComposedF[A] = StateT[IO, AppState, A]

  type MyComposedF[A] = StateT[IO, GamesState, A]

  type AppOp[A] = ReaderT[MyComposedF, Environment, A]

  val liveEnv = new LiveGameService with LiveGameSettingsProvider with LiveGameShowInstances with LiveGameSettingsInstances

  def readEnv: AppOp[Environment] = ReaderT.ask
}

// Env Reader => GamesState StateT