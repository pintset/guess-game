import cats.effect._
import cats.effect.unsafe.IORuntimeBuilder
import cats.implicits._

import cats.effect.unsafe.IORuntime
import cats.effect.unsafe.implicits.global

IO.println("Denis").unsafeRunSync()
