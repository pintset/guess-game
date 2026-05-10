package engine.service.core

trait GameSecretGenerator[F[_], Guess, Settings] {
  // В качестве настроек потом можно передать пути к файлам, где хранятся слова
  // Или сами прочитанные слова в виде коллекций тоже можно
  def generateSecret(settings: Settings): F[Guess]
}