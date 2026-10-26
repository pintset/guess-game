package game.common.distributed.client.services

import cats.effect.{Async, Resource, Sync}
import org.http4s.Uri
import org.http4s.client.websocket.{WSConnectionHighLevel, WSRequest}
import org.http4s.jdkhttpclient.JdkWSClient

object WsClient {
  def make[F[_]: Async](host: Uri): Resource[F, WSConnectionHighLevel[F]] =
    Resource.eval(Sync[F].delay(java.net.http.HttpClient.newHttpClient()))
      .flatMap { JdkWSClient[F](_).connectHighLevel(WSRequest(host)) }
}
