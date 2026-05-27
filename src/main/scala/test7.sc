trait Foo[A] {
  type B
  def value: B
}

implicit def fi = new Foo[Int] {
  type B = String
  val value = "Foo"
}

implicit def fs = new Foo[String] {
  type B = Boolean
  val value = false
}

def foo[T](t: T)(implicit f: Foo[T]): f.B = f.value

// Что происходит? Я через тип T, именно передавая значение 2,
// подтягиваю какой-то инстанс с типом B. И возвращаю B
// Если я возьму просто инстанс Foo[A], я получаю лишь одно значение
// типа B. А так я маплю все значения типа A в B
// Фактически def value: B это def value[A](a: A): B = 2
// Только тут ещё B может быть разным.

foo(2)
foo("")

import cats._
import cats.implicits._

// def foo[T](t: T)(implicit f: Foo[T], m: Monoid[f.B]): f.B = m.empty
// Два списка имплиситных параметров тоже не берёт
// def foo[T](t: T)(implicit f: Foo[T])(implicit m: Monoid[f.B]): f.B = m.empty

object Foo {
  type Aux[A0, B0] = Foo[A0] { type B = B0 }
}

// Как я понимаю, автор пытается сказать, когда говорит в обратную
// сторону B0 тоже мапится, это то что твой инстанс

new Foo[String] {
  type B = Boolean
  val value = false
}

// имеет тип, иными словами Aux[String, Boolean]
// Т.е. равенство в алиасе, имеет вес (т.к. оно равно) в обе стороны
// Aux это Foo. А Foo – это Aux.
// Фактически это такая разновидность type refinement
// Его проблема в том, что внутренний тип в этом случае
// лезет внаружу, хотя нельзя сказать что это недостаток,
// Если он, этот тип, как в твоём случае — фиксирован
// Скажем — domain.GuessResult[Guess]

// Причём, что интересно, в первом случае я подтягивал имплисит только
// только по первому параметру T, то в реализации ниже, уже и по второму
def foo[T, R](t: T)(implicit f: Foo.Aux[T, R], m: Monoid[R]): R = m.empty

// Но в обоих случаях сами параметры можно не указывать
foo(2)
// foo("") // Для Boolean моноид не определен. Но можно определить

