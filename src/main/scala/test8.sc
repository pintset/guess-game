trait Unwrap[T[_], R] {
  type Out
  def apply(tr: T[R]): Out
}

implicit val test = new Unwrap[List, Int] {
  override type Out = Boolean
  override def apply(tr: List[Int]): Out = false
}

test(List())

implicit val test2 = new Unwrap[List, String] {
  type Out = Int
  def apply(tr: List[String]): Int =
    tr.foldLeft(0)((sum, s) => sum + s.length)
}

test2(List("AAAAA", "BBB"))

// Если ты подашь тут тип T[R], то у тебя автоматически подтянется здесь
// имплисит, который способен с ним что-то сделать.
def extractor[T[_], R](in: T[R])(implicit unwrap: Unwrap[T, R]): unwrap.Out =
  unwrap(in)

// Только здесь ты вызываешь уже одну и ту же функцию, с одним именем, а она
// мало того что может принимать на вход значения разных типов, она ещё
// может и возвращать значения разных типов
extractor(List(1, 2, 3, 4, 5)) // false
extractor(List("AAAAA", "BBB")) // 8

