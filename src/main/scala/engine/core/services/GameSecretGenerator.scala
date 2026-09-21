package engine.core.services

trait GameSecretGenerator[F[_], S, G] {
  // В качестве настроек потом можно передать пути к файлам, где хранятся слова
  // Или сами прочитанные слова в виде коллекций тоже можно
  def generateSecret(settings: S): F[G]
}