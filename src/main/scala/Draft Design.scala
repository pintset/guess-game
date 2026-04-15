import cats._
import cats.implicits._
import cats.mtl.Ask
import client.model.domain.GuessResult.AttemptsAvailable

// Здесь тип A (Guess Type) зафиксирован на уровне тега множества,
// потому что во время игры одной не возможно наличие разных A
// Потому мы не пишем вот так
// case class Lost[A](answer: A) extends GameStatus
// Ведь если я пишу как выше, это означает что я могу во время выполнения программы
// возвращать Lost c разными типами. А это так не работает в моём случае.
// А в случае функтора работает, потому что тип B который он возвращает проиозвольный в момент
// вызова map
// A – это тип того что загадывается (слово или число в моём случае)
sealed abstract class GameStatus[A]
object GameStatus {
  case object Won extends GameStatus[Nothing]
  case class Lost[A](answer: A) extends GameStatus[A]
}

// A – GuessType
sealed abstract class GuessResult[A]
object GuessResult {
  // Количество жизней ещё не окончилось
  case object AttemptsAvailable extends GuessResult[Nothing]
  case class GameFinished[A](gameStatus: GameStatus[A]) extends GuessResult[A]
}

trait GamePlayService[F[_], A] {
  type Guess = A
  def guess(guessVal: Guess): F[GuessResult[Guess]]
}

trait GameSettingsProvider[F[_], A] {
  private type GameSettings = A
  val gameSettingsProvider: Service

  trait Service {
    def getSettings: F[A]
  }
}

trait GameSecretGenerator[F[_], A] {
  type Guess = A
  def generateSecret(): F[Guess]
}

// A – GameSettings
trait GameService[F[_], A, B] {
  // TODO Разобраться почему не работает подстановка. Работала
  // В книге про это было
  private type GameSettings = A
  private type Guess = B

  val gameService: Service

  trait Service {
    // TODO
    // Тут нужно через ридер я думаю
    // Т.е. сеттингс провайдер может не в стейт писать, в возаращать некоторый тип A
    // И этот тип A с сеттингами нужно будет передавать сюда
    // Другое дело что не все игры могут иметь какие-то сеттинги
    // Нужно подумать.
    // И ещё посмотри у Volpe, что лучше делать имплиситами, а что нет.
    def createGame(gameSettings: GameSettings): F[GamePlayService[F, Guess]]
  }
}

// Ещё будет сервис, который получает данные от пользователя каждый раз. Как он их получает, неизвестно
trait GameTerminal[F[_], A, B] {
  private type Guess = A
  private type GuessResult = B
  val gameTerminal: Service

  trait Service {
    def getNextGuess: F[Guess]
    def showGuessResult(guessResult: GuessResult): F[Unit]
  }
}

//def program[F[_] : ({ type L[G[_]] = Ask[G, GameSettingsProvider] })#L, A](): Unit = {
//  val ask = implicitly[Ask[F, GameSettingsProvider]]
//}

// В sc файлах так не прокатывает
//def program[F[_]: Monad: Ask[*[_], GameSettingsProvider], A](): Unit = {
//  val ask = implicitly[Ask[F, GameSettingsProvider]]
//  // ...
//}


object Main extends App {
  // GameTerminal как capability трейт
  def gameLoop[F[_]: Monad, Guess](gameTerminal: GameTerminal[F, Guess, GuessResult[Guess]]#Service, gamePlayService: GamePlayService[F, Guess]): F[Guess] = {
    def loop: F[Guess] = {
      for {
        guess <- gameTerminal.getNextGuess
        guessResult <- gamePlayService.guess(guess)
        _ <- gameTerminal.showGuessResult(guessResult)
      } yield guessResult match {
        case GuessResult.AttemptsAvailable => loop
        case GuessResult.GameFinished(answer) => answer.pure[F]
      }
    }

    loop
  }

  // This is how I want it to train myself
  def program[F[_]: Monad
  : Ask[*[_], GameSettingsProvider[F, GameSettings]]
  : Ask[*[_], GameService[F, GameSettings, Guess]]
  : Ask[*[_], GameTerminal[F, Guess, GuessResult[Guess]]], Guess, GameSettings
  ] =
    for {
      settingsProvider <- implicitly[Ask[F, GameSettingsProvider[F, GameSettings]]].ask
      settings <- settingsProvider.gameSettingsProvider.getSettings

      // Получаем сервис для создания игры
      gameService <- implicitly[Ask[F, GameService[F, GameSettings, Guess]]].ask

      // Получаем сервис, который будет возвращать ход пользователя
      gameTerminal <- implicitly[Ask[F, GameTerminal[F, Guess, GuessResult[Guess]]]].ask

      gamePlayService <- gameService.gameService.createGame(settings)

      _ <- gameLoop[F, Guess](gameTerminal.gameTerminal, gamePlayService)
    } yield settings

  println("Hello, world!")
}