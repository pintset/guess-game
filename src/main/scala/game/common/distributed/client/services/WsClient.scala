package game.common.distributed.client.services

import cats.effect.implicits.genConcurrentOps_
import cats.effect.{Async, Resource, Sync}
import cats.implicits.catsSyntaxApplicativeId
import org.http4s.Uri
import org.http4s.client.websocket.{WSConnectionHighLevel, WSRequest}
import org.http4s.jdkhttpclient.JdkWSClient

//object WsClient {
////  def make[F[_]: Async](host: Uri): Resource[F, WSConnectionHighLevel[F]] =
////    Resource.eval(Sync[F].delay(java.net.http.HttpClient.newHttpClient()))
////      .flatMap { JdkWSClient[F](_).connectHighLevel(WSRequest(host))
////    }
//
//  def make[F[_]: Async](host: Uri): Resource[F, None.type] =
//    Resource.eval(None.pure[F])
//
//  def clientMaker[F[_]: Async](host: Uri): Resource[F, WSConnectionHighLevel[F]] =
//    Resource.eval(Sync[F].delay(java.net.http.HttpClient.newHttpClient()))
//      .flatMap { JdkWSClient[F](_).connectHighLevel(WSRequest(host)) }
//}

// TODO
// 1. Попробовать пробросить сюда httpСlient другой, который я уже использую
// 2. Научиться пересоздавать его.
// 3. Научиться его закрывать.