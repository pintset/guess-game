package engine.core.effects

import cats.effect.std.Console

trait Terminal[F[_]] {
  def readLine: F[String]
  def print(text: String): F[Unit]
  def printLine(text: String): F[Unit]
  def printError(text: String): F[Unit]
  def printErrorLine(text: String): F[Unit]
}

object Terminal {
  def apply[F[_]: Terminal]: Terminal[F] = implicitly

  def console[F[_]: Console]: Terminal[F] =
    new Terminal[F] {
      def readLine: F[String]                   = Console[F].readLine
      def print(text: String): F[Unit]          = Console[F].print(text)
      def printLine(text: String): F[Unit]      = Console[F].println(text)
      def printError(text: String): F[Unit]     = Console[F].print(text)
      def printErrorLine(text: String): F[Unit] = Console[F].println(text)
    }
}