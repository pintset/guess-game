import MyImplicits.guessResultShow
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
// GuessFeedback подать как трейт какой-то? Сделать какой-то capability трейт?
// Если да, то как? Либо case сделать трейтом, который нужно реализовать
// Плюс мне ещё нужно сделать бизнес логику, которая будет этот самый guess feedback обрабаывать
// Типа писать вот это — ваше число меньше больше и всё такое. Реально — эта штука которую надо
// присоединить к логике отдельно.
// Отображение в принципе (подскажку) сделать можно — через Show. Show будет рендерить какой-то конкретный тип
// И когда у этого типа будет больше данных — всё будет нормально. Он больше в терминале и покажет.
// Тут проблемы нет.
// Проблема состоит в том, что мне нужно сделать тип AttemptsAvailable более богатым, и всё ещё он должен проходить
// через стандартную логику
// Я могу сделать расширение кейса Atttempts Available через имплисит — т.е. добавить поля, которых у него по сути нет
// Но я должен поддержать ещё сериализацию этого всего. Ведь оно пойдет по каналам данных в итоге между сервером и клиентом
// Сериализовывать ты можешь просто другой тип пробовать — вот этот тот, который станет контейнером для этого
// Т.е. тебе нужно будет написать другой декодер encoder в Circe, и таким образом ты сможешь протолкнуть больше данных,
// Ведь данные под этот тип тебе будут доступны. Ты можешь сереализовать тип враппер, который внутри себя будет содержать код
// attempts available. По крайней мере гипотетически это должно сработать.
// Сеттинги, кстати говоря, тоже можно подать каким-то таким образом. Они могут быть, а могут и не быть. Тут подумаем.
sealed abstract class GuessResult[A] {
  def gameFinished: Boolean = this match {
    case AttemptsAvailable => false
    case _ => true
  }
}

object GuessResult {
  // Количество жизней ещё не окончилось
  case object AttemptsAvailable extends GuessResult[Nothing]
  case class GameFinished[A](gameStatus: GameStatus[A]) extends GuessResult[A]
}

// Это конкретный кастомный GuessFeedback, рассчитанный только на инты или на враппер для интов (т.е. чисел)
sealed abstract class GuessFeedback
object GuessFeedback {
  case object Lower extends GuessFeedback
  case object Greater extends GuessFeedback

  implicit val guessFeedbackShow: Show[GuessFeedback] = Show.show {
    case Lower => "lower"
    case Greater => "greater"
  }
}

trait GuessFeedbackProvider[F[_]] {
  def getLatestFeedback: F[GuessFeedback]
  def setFeedback(guessFeedback: GuessFeedback): F[Unit]
}

// Напишем теперь Show под конкретныую реализацию
// Сейчас ты можешь засунуть это в стейт, к примеру. И возвратить наверное через него
// Ведь когда ты напишешь getFeedback – эта функция должна этот feedBack откуда то взять.
// И кто-то его туда должен положить — это очень похоже на стейт.
// Твой имплисит должен принимать сервис, или другой имплисит, который может веруть GuessFeedback
// И это можно сделать через StateT. Вопрос в другом, где взять GuessFeedback в случае обена по сети?
// Там можно это сделать вот так: пишешь специализированный парсер на GuessResult
// И парсишь там свой тип, в качестве GuessResult. Т.е. у тебя будет свой circe endoder, decoder
// После того как распарсил, нужно положить их в стейт. Твой сервис, который отвечает за GuessFeedback
// будет способен эти данные вернуть.
trait Display[F[_], A] {
  def display(a: A): F[String]
}

object MyImplicits {
//  implicit def guessResultShow[F[_]: Functor](implicit feedbackProvider: GuessFeedbackProvider[F], feedbackShow: Show[GuessFeedback]): Show[GuessResult[Int]] = Show.show {
//    case GuessResult.AttemptsAvailable =>
//      feedbackProvider.getLatestFeedback.map(feedbackShow.show)
//
//  }

  // FeedbackProvider будет забирать данные из стейта
  // И туда ему же их будут подкладывать
  implicit def guessResultShow[F[_]: Applicative](implicit feedbackProvider: GuessFeedbackProvider[F], feedbackShow: Show[GuessFeedback], gameStatusShow: Show[GameStatus[Int]]): Display[F, GuessResult[Int]] = new Display[F, GuessResult[Int]] {
    override def display(a: GuessResult[Int]): F[String] =
      a match {
        case GuessResult.AttemptsAvailable =>
          feedbackProvider.getLatestFeedback.map(feedbackShow.show)
        case GuessResult.GameFinished(gameStatus) =>
          gameStatus.show.pure[F]
      }
  }
}

trait GamePlayService[F[_], A] {
  type Guess = A
  def guess(guessVal: Guess): F[GuessResult[Guess]]
}

trait GameSettingsProvider[F[_], A] {
  private type GameSettings = A
  def getSettings: F[A]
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

  def getNextGuess: F[Guess]
  def showGuessResult(guessResult: GuessResult): F[Unit]
}

//def program[F[_] : ({ type L[G[_]] = Ask[G, GameSettingsProvider] })#L, A](): Unit = {
//  val ask = implicitly[Ask[F, GameSettingsProvider]]
//}

// В sc файлах так не прокатывает
//def program[F[_]: Monad: Ask[*[_], GameSettingsProvider], A](): Unit = {
//  val ask = implicitly[Ask[F, GameSettingsProvider]]
//  // ...
//}

trait Services[F[_], A, B] {
  type GameSettings = A
  type Guess = B

  def gameSettingsProvider: GameSettingsProvider[F, GameSettings]
  def gameService: GameService[F, GameSettings, Guess]
  def gameTerminal: GameTerminal[F, Guess, GuessResult[Guess]]
}



object Main extends App {
  // GameTerminal как capability трейт
  def gameLoop[F[_]: Monad, Guess](gameTerminal: GameTerminal[F, Guess, GuessResult[Guess]], gamePlayService: GamePlayService[F, Guess]): F[Guess] = {
    def loop: F[Guess] = {
      gameTerminal.getNextGuess >>= gamePlayService.guess >>= { guessResult =>
        gameTerminal.showGuessResult(guessResult) *> { guessResult match {
          case GuessResult.AttemptsAvailable => loop
          case GuessResult.GameFinished(answer) => answer.pure[F]
        }}
      }

    loop
  }

  // This is how I want it to train myself
  def program[F[_]: Monad, GuessSettings, Guess](implicit services: Ask[F, Services[F, GuessSettings, Guess]]) =
    for {
      env <- services.ask
      settings <- env.gameSettingsProvider.getSettings
      gamePlayService <- env.gameService.gameService.createGame(settings)

      _ <- gameLoop[F, Guess](env.gameTerminal, gamePlayService)
    } yield settings

//  def program2[F[_]: Monad
//  : Ask[*[_], GameSettingsProvider[F, GameSettings]]
//  : Ask[*[_], GameService[F, GameSettings, Guess]]
//  : Ask[*[_], GameTerminal[F, Guess, GuessResult[Guess]]], Guess, GameSettings
//  ] =
//    for {
//      settingsProvider <- implicitly[Ask[F, GameSettingsProvider[F, GameSettings]]].ask
//      settings <- settingsProvider.gameSettingsProvider.getSettings
//
//      // Получаем сервис для создания игры
//      gameService <- implicitly[Ask[F, GameService[F, GameSettings, Guess]]].ask
//
//      // Получаем сервис, который будет возвращать ход пользователя
//      gameTerminal <- implicitly[Ask[F, GameTerminal[F, Guess, GuessResult[Guess]]]].ask
//
//      gamePlayService <- gameService.gameService.createGame(settings)
//
//      _ <- gameLoop[F, Guess](gameTerminal.gameTerminal, gamePlayService)
//    } yield settings

  println("Hello, world!")
}