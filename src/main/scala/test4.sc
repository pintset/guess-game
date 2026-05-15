import shapeless.Generic
import shapeless.KeyConstraint.Keys
// Source - https://stackoverflow.com/a/38543999
// Posted by user355252
// Retrieved 2026-05-12, License - CC BY-SA 3.0

trait LabelledGeneric[T] {
  type Repr
}

// def fieldNames[T](implicit gen: LabelledGeneric[T], keys: Keys[gen.Repr]): keys.Repr = ???
// Source - https://stackoverflow.com/a/38543999
// Posted by user355252
// Retrieved 2026-05-12, License - CC BY-SA 3.0

object Generic {
  // Т.е. ты передаёшь тут два параметра в Aux
  // Эти параметры раздельны в Aux — независимы друг от друга
  // а Generic[T} строит между ними релейшн, они становятся связанными
  type Aux[T, Repr0] = Generic[T] { type Repr = Repr0 }
}
def foo[T, Repr, K](
     implicit gen: Generic.Aux[T, Repr],
                     keys: Keys.Aux[Repr, K]
 ): K …