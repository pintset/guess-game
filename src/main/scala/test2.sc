trait Transform[R] {
  type Out
}

object Transform {
  type Aux[R, O] = Transform[R] { type Out = O }
}

case class GuessResultWithFeedback[R, F](result: R, feedback: F)

class WithFeedback[R, FB]
  extends Transform[R] {

  type Out =
    GuessResultWithFeedback[R, FB]
}

trait GuessGameApp[F[_]] {
  type GuessResult

  def run: F[GuessResult]
}

trait MyApp[F[_]] extends GuessGameApp[F] {
  type GuessResult = Int
}

type Result0 = Int
type Result1 = WithFeedback[Int, String]#Out

case class Logged[R](value: R)
case class WithMetadata[R](value: R)

// Т.е. можно просто добавлять нужные тебе типы внутрь трейта
// Out был добавлен в данном случае. Он был добавлен, потому что Transform был вмикшен, а там есть Out
// Но я могу вмиксить несколько Transform. Что тогда?
class AddFeedback[R] extends Transform[R] {
  type Out = GuessResultWithFeedback[R, String]
}

// Оборачиваем в класс, чтобы удлинить. Получится AddLoging#Out
class AddLogging[R] extends Transform[R] {
  type Out = Logged[R]
}

type Step1 = AddFeedback[Int]#Out
type Step2 = AddLogging[Step1]#Out

//Logged[
//  GuessResultWithFeedback[
//    Int,
//    String
//  ]
//]

trait GameModule[F[_], R] {
  def run: F[R]
}

class FromApp[F[_]](app: GuessGameApp[F]) {
  type R = app.GuessResult

  def module: GameModule[F, R] =
    new GameModule[F, R] {
      def run = app.run
    }
}

// Тут получился декоратор по сути.
class FeedbackModule[F[_], R](underlying: GameModule[F, R]) extends GameModule[F, GuessResultWithFeedback[R, String]
] {
  def run =
    ???
}