package game.common.distributed.client.ws

import cats.effect.implicits.genSpawnOps_
import cats.effect.kernel.Resource
import cats.effect.std.{Console, Queue}
import cats.effect._
import cats.implicits.toFunctorOps
import cats.syntax.flatMap._
import game.common.ResourceDebug
import org.http4s.client.websocket.{WSConnectionHighLevel, WSFrame, WSRequest}
import org.http4s.jdkhttpclient.JdkWSClient
import org.http4s.Uri

trait WsClientLowLevel[F[_]] {
  def send(message: String): F[Unit]
  def receive: F[String]
}

object WsClientLowLevel {
  def make[F[_]: Async: Console](uri: Uri): Resource[F, WsClientLowLevel[F]] = {
    // TODO Попробовать пробросить сюда httpСlient другой, который я уже использую
    // Ведь клиент у тебя один уже есть. У тебя одновременно есть и httpClient, и WSCLient
    // А так получается что ты тут один лишний создаешь.
    val clientBuilderF: Resource[F, Resource[F, WSConnectionHighLevel[F]]] =
      Resource
        .fromAutoCloseable(Sync[F].delay(java.net.http.HttpClient.newHttpClient()))
        .onFinalizeCase(ResourceDebug.onFinalize[F]("HttpClient"))
        .map { httpClient =>
          JdkWSClient[F](httpClient).connectHighLevel(WSRequest(uri))
            .onFinalizeCase(ResourceDebug.onFinalize[F]("JdkWSClient"))
        }

    clientBuilderF.flatMap { clientBuilder =>
      Resource.eval(Queue.unbounded[F, String]).flatMap { queue =>
        AllocatedClient.make(clientBuilder, queue).map { allocatedClient =>
          new WsClientLowLevel[F] {
            def send(message: String): F[Unit] =
              allocatedClient.get
                .flatMap { case (client, failure) =>
                  client.send(WSFrame.Text(message))
                    .race(failure.flatMap(_ => Spawn[F].never[Unit]))
                    .map(_.merge)
                }

            def receive: F[String] =
              allocatedClient.get.flatMap { case (_, failure) =>
                queue.take
                  .race(failure.flatMap(_ => Spawn[F].never[String]))
                  .map(_.merge)
              }
          }
        }
      }.onFinalizeCase(ResourceDebug.onFinalize[F]("WSClient"))
    }
  }
}