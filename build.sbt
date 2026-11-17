val Http4sVersion = "0.23.38"
val CirceVersion  = "0.14.17"
val CirceExtrasVersion = "0.14.4"
val LogbackVersion = "1.6.6"

ThisBuild / version := "0.1.0-SNAPSHOT"
ThisBuild / scalaVersion := "2.13.18"

lazy val root = (project in file("."))
  .settings(
    name := "guess-number-game-new",

    Compile / run / fork := true,

    Compile / run / javaOptions ++= Seq(
      "-Xms256m",
      "-Xmx512m",
      "-XX:+UseG1GC"
    ),

    libraryDependencies ++= Seq(
      //      "org.typelevel" %% "cats-core"   % "2.9.0",
      //      "org.typelevel" %% "cats-effect" % "3.4.1",

      "org.http4s"       %% "http4s-ember-server"    % Http4sVersion,
      "org.http4s"       %% "http4s-ember-client"    % Http4sVersion,
      "org.http4s"       %% "http4s-circe"           % Http4sVersion,
      "org.http4s"       %% "http4s-dsl"             % Http4sVersion,
      "org.http4s"       %% "http4s-jdk-http-client" % "0.10.0",
      "io.circe"         %% "circe-generic"          % CirceVersion,
      "io.circe"         %% "circe-generic-extras"   % CirceExtrasVersion,
      "io.circe"         %% "circe-parser"           % CirceVersion,
      "com.github.cb372" %% "cats-retry"             % "3.1.3",
      "ch.qos.logback"   %  "logback-classic"        % LogbackVersion % Runtime,

      "org.typelevel" %% "cats-mtl" % "1.7.0"
    ),

    //    // И добавьте это ПРИНУДИТЕЛЬНОЕ выравнивание
    //    dependencyOverrides ++= Seq(
    //      "org.typelevel" %% "cats-core" % "2.9.0",
    //      "org.typelevel" %% "cats-kernel" % "2.9.0"
    //    ),

    addCompilerPlugin("org.typelevel" % "kind-projector" % "0.13.4" cross CrossVersion.full)
  )