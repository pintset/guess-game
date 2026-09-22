package game.common.distributed.client

import cats.MonadThrow
import cats.implicits.{toFlatMapOps, toFunctorOps}
import engine.core.services.{GamePlay, GameService}
import game.common.distributed.{GuessCodec, ResultCodec, SettingsCodec}
import cats.syntax.either._
import game.common.distributed.server.service.ServerDomainToDtoGameService

// TODO По идее, подав другие (обратные функции) я должен получить фактически одинаковые реализации
// Вопрос такой. Можно ли подать сюда ординарные функции, и получить обратный функционал?
// Подать две dTO, и одну toDomain
// И наоборот, подать две toDomain, и одну toDto. Что будет в этом случае? Конверсия настроек из Dto
// Этот код отправляет запрос на сервер. Поэтому домен конвертирует в dto, а когда получает ответ от сервера, он получает результат
// в виде dto, и конвертирует его в domain
// Таким образом на стороне сервера у меня есть подобный сервис, которы
// 1. Принимает настройки в видео dto и приводит их в домен, и отдаёт Id
// 2. Принимает guess в dto, конв в домен, делает гесс, результат в dto и возвращает назад.
object RemoteGameServiceDto {
  def make[F[_]: MonadThrow, S, G, R, DS, DG, DR](service: GameService[F, DS, DG, DR])(implicit
    sCodec: SettingsCodec[S, DS],
    gCodec: GuessCodec[S, G, DG],
    rCodec: ResultCodec[S, R, DR]
  ): GameService[F, S, G, R] =
    new GameService[F, S, G, R] {
      def createGame(settings: S): F[GamePlay[F, G, R]] =
        service.createGame(sCodec.toDto(settings)).map { gamePlay =>
          new GamePlay[F, G, R] {
            def makeGuess(guess: G): F[R] =
              gamePlay.makeGuess(gCodec.toDto(guess)).flatMap { r =>
                rCodec.toDomain(settings, r)
                  .leftMap(ServerDomainToDtoGameService.Error.ValidationFailure)
                  .liftTo[F]
              }
          }
        }
    }
}