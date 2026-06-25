trait SomeTrait {
  type A
  type B

  def doSomething(a: A): B
}

object SomeTrait {
  type Aux[A0, B0] = SomeTrait { type A = A0; type B = B0 }
}

case class SomeTypeForA(x: Int, y: String)

def make(): SomeTrait.Aux[SomeTypeForA, String] = new SomeTrait {
  type A = SomeTypeForA
  type B = String

  def doSomething(a: A): B =
    s"x: ${a.x}; y: ${a.y}"
}

// Это работает, но IDE черкает красным (IntelliJ)
def useSomeTrait(someVal: SomeTypeForA, someTrait: SomeTrait { type A = SomeTypeForA }): Unit =
  println(someTrait.doSomething(someVal))

val someVal = SomeTypeForA(1, "A")
val someTrait = make()

useSomeTrait(someVal, someTrait)