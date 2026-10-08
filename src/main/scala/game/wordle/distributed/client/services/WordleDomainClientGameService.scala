package game.wordle.distributed.client.services

import engine.core.services.GameService
import game.wordle.domain.WordleSettings

object WordleDomainClientGameService {
  def make[F[_]] =
    new GameService[F, WordleSettings, String, ]()
}

// Решить, как проводить валидацию. Раньше у меня доменный сервис переводил данные в DTO. А теперь не понятно что.
// Т.е. путь был такой Консоль -> Валидация -> Доменный сервис -> DTO -> Server -> DTO -> Domain -> Ответ -> Dto -> клиент -> Domain
// А теперь я хочу принять ответ с консоли в терминологии DTO, и локально в GameService его провалидировать. По сути
// Я осуществляю смещение валидации в сервис. Возможно есть смысл остановиться, и сделать это сначала для NumberGame
