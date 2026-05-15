trait Printer {
  type SomeType1
  type SomeType2

  def deserializeType1(s: String): SomeType1
  def deserializeType2(s: String): SomeType2
}

trait DefaultPrinter extends Printer {
  type SomeType1 = Int
  type SomeType2 = String

  override def deserializeType1(s: String): Int = s.toInt
  override def deserializeType2(s: String): String = s
}

trait WithExtendedSecondType extends Printer {
  type SomeType2 = (super.SomeType2, Double)

  abstract override def deserializeType2(s: String): SomeType2 =
    (super.deserializeType2(s), s.toDouble)
}

type EnhancedOriginalPrinter = DefaultPrinter with WithExtendedSecondType