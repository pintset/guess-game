package game.common

import cats.effect.kernel.Resource.ExitCase
import cats.effect.std.Console

object ResourceDebug {
  def onFinalize[F[_]: Console](resourceName: String)(exitCase: ExitCase): F[Unit] = exitCase match {
    case ExitCase.Succeeded =>
      Console[F].println(s"[DEBUG] Resource $resourceName released successfully (Succeeded)")

    case ExitCase.Errored(e) =>
      Console[F].println(s"[DEBUG] Resource $resourceName released with ERROR: $e")

    case ExitCase.Canceled =>
      Console[F].println(s"[DEBUG] Resource $resourceName release was CANCELED (Fiber got cancelled!)")
  }
}

//Resource.eval(Sync[F].delay(java.net.http.HttpClient.newHttpClient()))
//  .onFinalizeCase(ResourceDebug.onFinalize[F]("HttpClient"))
//  .flatMap {
//    JdkWSClient[F](_).connectHighLevel(WSRequest(host))
//      .onFinalizeCase(ResourceDebug.onFinalize[F]("JdkWSClient"))
//  }