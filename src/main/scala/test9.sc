trait GuessGameApp[F[_]] {
  type GuessResult

  def run: F[GuessResult]
}

trait Transform[R] {
  type Out
}

object Transform {
  type Aux[R, O] = Transform[R] { type Out = O }
}

case class GuessResultWithFeedback[R, F](result: R,  feedback: F)

class WithFeedback[R, FB] extends Transform[R] {
  type Out = GuessResultWithFeedback[R, FB]
}

trait MyApp[F[_]] extends GuessGameApp[F] {

  type GuessResult = Int
}

type Result0 = Int
type Result1 = WithFeedback[Int, String]#Out // GuessResultWithFeedback[Int, String]


case class Logged[R](value: R)
case class WithMetadata[R](value: R)

class AddFeedback[R] extends Transform[R] {
  type Out = GuessResultWithFeedback[R, String]
}

class AddLogging[R] extends Transform[R] {
  type Out = Logged[R]
}

type Step1 = AddFeedback[Int]#Out   // GuessResultWithFeedback[Int, String]
type Step2 = AddLogging[Step1]#Out  // Logged[GuessResultWithFeedback[Int, String]]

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

class FeedbackModule[F[_], R](underlying: GameModule[F, R]) extends GameModule[F, GuessResultWithFeedback[R, String]] {
  def run =
    ???
}
