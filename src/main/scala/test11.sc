trait SomeTrait {
  type A
  type B

  def doSomething(a: A): B
}

case class SomeTypeForA(x: Int, y: String)

def make(): SomeTrait { type A = SomeTypeForA } = new SomeTrait {
  type A = SomeTypeForA
  type B = String

  def doSomething(a: A): B =
    s"x: ${a.x}; y: ${a.y}"
}

def useSomeTrait(someVal: SomeTypeForA, someTrait: SomeTrait { type A = SomeTypeForA }): Unit =
  println(someTrait.doSomething(someVal))

val someVal = SomeTypeForA(1, "A")
val someTrait = make()

useSomeTrait(someVal, someTrait)