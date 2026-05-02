package engine.service.core

trait GameSecretGenerator[F[_], A, B] {
  type Guess = A
  type Settings = B

  // В качестве настроек потом можно передать пути к файлам, где хранятся слова
  // Или сами прочитанные слова в виде коллекций тоже можно
  def generateSecret(settings: Settings): F[Guess]
}