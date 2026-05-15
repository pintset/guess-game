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
  type BaseSomeType2          // исходный тип SomeType2 до модификации
  override type SomeType2 = (BaseSomeType2, Double)

  // Абстрактный метод, возвращающий оригинальное значение
  def originalDeserializeType2(s: String): BaseSomeType2

  override def deserializeType2(s: String): SomeType2 = {
    val orig = originalDeserializeType2(s)
    (orig, s.toDouble)
  }
}

// Использование
val printer = new DefaultPrinter with WithExtendedSecondType {
  type BaseSomeType2 = String
  // Вызываем метод именно из DefaultPrinter, приводя к нужному типу
  def originalDeserializeType2(s: String): String =
    super[DefaultPrinter].deserializeType2(s).asInstanceOf[String]
}

println(printer.deserializeType2("hello")) // (hello,0.0)