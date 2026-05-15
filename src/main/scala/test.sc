trait GuessGameApp[F[_]] {
  type GuessResult

  def run: F[GuessResult]
}

// Тут у тебя две переменные, не связанные
// Одна в сигнатуре трейта, вторая внутри
// Тот параметр трейта, как функции снаружи (R) может быть использован внутри, даже в определении Out
// Но пока никак не используется
// Out никак не инициализирован, а для того чтобы создать конкретный трейт R придется точно указывать
// R как бы Required. Т.е. ты не можешь сделать extends Transform ну указав R. A Out может не указывать
// Ещё это похоже на тайп билдер функцию. Где R – входной тип-аргумент, а Out – это выходной. Поэтому трансформ
// Т.е. R будет трансформироваться в Out, но пока неизвестно как. Ниже не определено
trait Transform[R] {
  type Out
}

case class GuessResultWithFeedback[R, F](result: R, feedback: F)

// А вот здесь уже определено. Здесь Any c помощью GuessResultWithFeedback
// трансформируется в GuessResultWithFeedback[Any, FB], который присваивается в Out
class WithFeedback[FB] extends Transform[Any] {
  type Out = GuessResultWithFeedback[Any, FB]
}

