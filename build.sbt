val Http4sVersion = "0.23.39"
val CirceVersion  = "0.14.17"

ThisBuild / version := "0.1.0-SNAPSHOT"
ThisBuild / scalaVersion := "2.13.18"

lazy val root = (project in file("."))
  .settings(
    name := "guess-game",

    libraryDependencies ++= Seq(
      "org.http4s"       %% "http4s-ember-server"    % Http4sVersion,
      "org.http4s"       %% "http4s-ember-client"    % Http4sVersion,
      "org.http4s"       %% "http4s-circe"           % Http4sVersion,
      "org.http4s"       %% "http4s-dsl"             % Http4sVersion,
      "org.http4s"       %% "http4s-jdk-http-client" % "0.10.0",
      "io.circe"         %% "circe-generic"          % CirceVersion,
      "io.circe"         %% "circe-generic-extras"   % "0.14.4",
      "io.circe"         %% "circe-parser"           % CirceVersion,
      "com.github.cb372" %% "cats-retry"             % "3.1.3",
      "ch.qos.logback"   %  "logback-classic"        % "1.6.8" % Runtime,

      "org.typelevel" %% "cats-mtl" % "1.7.0"
    ),

    addCompilerPlugin("org.typelevel" % "kind-projector" % "0.13.4" cross CrossVersion.full)
  )