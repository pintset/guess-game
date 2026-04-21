package client.app.config

import client.service.{GameSecretGenerator, LiveGameSecretGenerator}
import client.service.GameSecretGenerator.GameSecretGeneratorOp

//trait GameSettingsInstances {
//  implicit val secretGenerator: GameSecretGenerator[GameSecretGeneratorOp, Int]
//}
//
//trait LiveGameSettingsInstances extends GameSettingsInstances {
//  implicit val secretGenerator: GameSecretGenerator[GameSecretGeneratorOp, Int] = new LiveGameSecretGenerator {}
//}