# Guess Game

## Introduction

Guess Game is a project for my own education, during which I set myself different tasks and implemented them. Scala 2.13 and Typelevel stack were used for implementation. Tested and works with **Java 25**, but I suppose should work with 21 as well. The games themselves (domain) are simple, which allows to study different engineering approaches and resolve different technical challenges without wasting the time on domain.

## Game Idea

The game itself is a kind of engine or framework — generic guess game. It introduces artifacts, which are common for different guess-like games. Moreover, it abstracts not only on the domain/functional requirements level, but does the same on the technical requirements level as well.

In particular, the generic functional game requirements are materialized in the following way (as the Tagless Final program below):
```scala
case class GuessGame[F[_]: Monad, S, G, R: GameStatus](
  gameSettings: GameSettings[F, S],
  gameService: GameService[F, S, G, R],
  makeTerminal: S => F[GameTerminal[F, G, R]]
) {
  private def playGame(game: GamePlay[F, G, R], terminal: GameTerminal[F, G, R]): F[Unit] =
    terminal.getGuess
      .flatMap(game.makeGuess)
      .flatTap(terminal.displayGuessResult)
      .iterateUntil(_.gameIsFinished)
      .void

  def run: F[Unit] =
    gameSettings.getSettings >>= { settings =>
      makeTerminal(settings) >>= { terminal =>
        gameService.createGame(settings) >>= { playGame(_, terminal) }
      }
    }
}
```

So the idea is the following:
1. Games have settings, meaning the player sets some fully or partially before the game begins
2. There is a secret — something what is "thought" by the program and need to be guessed by the player
3. For each guess attempt of the player the program provides some feedback. The feedback can be very general and simple, like "Your guess was right", or "Your guess was wrong". Or it can be more informative so it increases the chances of the player to guess the secret during the subsequent guess attempts.
4. There is a condition, when the game is finished. In general, a game finishes because it was won, lost or stopped/cancelled. The guess games are usually limited by the number of guess attempts, so the game is considered lost when the player used all the attempts and failed to guess the secret.

In other words, the program above takes some settings, creates a game using them and then runs the game until it is not finished (won, lost or cancelled) by accepting the guesses from the user and providing some feedback for each of those guesses.

From the technical point of view (technical requirements), the generic guess game can be run as a:
1. Standalone console app. Means it uses memory as a communication layer between the components.
2. Console client + server app. Means it uses memory and network as a communication layer between the compoments. Two generic clients are available: HTTP only and HTTP + WebSocket (HTTP for the initial settings, WebSocket for the guesses). The server is single and supports both.

Two games are created basing on this guess game framework: Guess Number and Wordle.

## Project Structure

Below you can find the project structure (packages tree) and some comments about the contents of the packages

```
```text
┌── engine { Contains generic guess game implementation }
│   ├── core { Game core }
│   │   ├── domain
│   │   ├── effects
│   │   ├── programs
│   │   └── services
│   └── feedback { Game core has a very basic feedback (guess/game result). So this package extends game core guess result with feedback }
│       ├── domain
│       └── services
└── game { Game implementations }
    ├── common { Common game (engine core + feedback) implementation. Can be used by any specific guess game }
    │   ├── distributed { Client/Server game implementation }
    │   │   ├── client
    │   │   │   ├── common { Transport agnostic generic implementations }
    │   │   │   │   └── services
    │   │   │   ├── http { HTTP related generic implementations }
    │   │   │   │   └── services
    │   │   │   └── ws { WebSocket related generic implementations }
    │   │   │       └── services
    │   │   └── server { Server side generic implementaions }
    │   │       ├── routes
    │   │       └── services
    │   ├── codecs { Common codecs (Domain <-> DTO converters + JSON (de)serialization }
    │   ├── services { Common services for client and server }
    │   └── utils { Monitor synchronization primitive and in-memory cache with TTL }
    ├── number { Guess number game implementation. Uses engine and game packages to create specific executable instance }
    │   ├── common
    │   ├── distributed
    │   │   ├── client { Contains NumberGameClientApp to run the client separately }
    │   │   ├── codecs
    │   │   ├── dto
    │   │   └── server { Contains NumberGameServerApp to run the server separately }
    │   ├── domain
    │   ├── services
    │   └── standalone { Contains NumberGameApp to run the game as a console standalone app, or as a distributed app in one click }
    └── wordle { Wordle game implementation. Has mostly the same structure as package above (Guess Number game) }
```

## How To Run

The project contains two games to run: Guess Number game and Wordle (Guess Word game). Below you will find out how to run Guess Number game. You can run Wordle in similar way (check corresponding packages (with the same names) inside `wordle` package).

For the quick single run the most convenient file to use is `/scala/game/number/standalone/NumberGameApp.scala`
```scala
object NumberGameApp extends ResourceApp.Simple {
  implicit val terminal: Terminal[IO] = Terminal.console[IO]
  private val url = uri"http://localhost:9001"

  def run: Resource[IO, Unit] =
    // Resource.eval(NumberGame.Console.app[IO].flatMap(_.run))
    // NumberGame.Http.distributedApp[IO](url)
    NumberGame.Ws.distributedApp[IO](url)
}
```
You need to keep one line uncommented. Each line is a different technical implementation:
1. `Resource.eval(NumberGame.Console.app[IO].flatMap(_.run))` — a simple console app
2. `NumberGame.Http.distributedApp[IO](url)` — runs client and server as a single app. HTTP is used for interaction of the client and the server. Right after the game is finished, both the client and the server are shut down.
3. `NumberGame.Ws.distributedApp[IO](url)` — the same as HTTP, except in addition uses Web Sockets during the guess/feedback cycle communication.

You can also run the server separately, so you can run the client multiple times, or run multiple clients.
`/scala/game/number/distributed/server/NumberGameServerApp.scala`
```scala
object NumberGameServerApp extends IOApp.Simple {
  def run: IO[Unit] =
    NumberGame.Remote.serverApp[IO](uri"http://localhost:9001").useForever
}
```

Here is the contents of the client
`/scala/game/number/distributed/client/NumberGameClientApp.scala`
```scala
object NumberGameClientApp extends ResourceApp.Simple {
  implicit val terminal: Terminal[IO] = Terminal.console[IO]
  private val url = uri"http://localhost:9001"

  def run: Resource[IO, Unit] =
    // NumberGame.Http.clientApp[IO](url).runWithRecovery
    NumberGame.Ws.clientApp[IO](url).runWithRecovery
}
```

The same, you need one line from the two above:
1. `NumberGame.Http.clientApp[IO](url).runWithRecovery` runs client in HTTP-mode only
2. `NumberGame.Ws.clientApp[IO](url).runWithRecovery` adds Web Sockets on top

Here are paths for the Wordle game apps to run:
1. Standalone: `/scala/game/wordle/standalone/WordleGameApp.scala`
2. Server: `/scala/game/wordle/distributed/server/WordleServerApp.scala`
3. Client: `/scala/game/wordle/distributed/client/WordleClientApp.scala`

## Implemented Features and Ideas

1. `engine`
	1. Implements common game program (`GuessGame`) and provides common implementations for services where possible, or simply defines contracts.
	2. `GameService` and `GamePlay` produced by the former intentionally encapsulate game identity. So `GuessGame` program has no any notion of it as well. Meaning, in case of a simple standalone app the uniquness of the game is technically the game instance itself (game as a value in FP meaning (immutability) or reference in OOP/underlying meaning). In case of a distributed app, `GameId` is introduced for game play uniqueness, but it is hidden inside underlying separate implementation outside engine. `GuessGame` program implementation stays the same. Overall, I did not want to propagate any technical details, like ID to the top program to keep the business logic as clean as possible.
	3. `engine/core` has a very basic game result/feedback for each guess. It is just `GameFinished(Won/Lost)` or `AttemptsAvailable`. That was intentional as well. I wanted to implement detailed feedback as an extension to the core, instead of crafting single sum type. So feedback extension is being kept in a separate package `engine/feedback`
2. `game/common/distributed`
	1. Contains implementations, which extends `engine` and splits it to client and server. In the beginning I used `GuessGame` with apporpriate services on both sides, on the client and the server, where on the server side `Terminal` (`Console`) was a couple of queues, to/from which data from HTTP layer were submitted (so technically HTTP became a console). However, later I removed it and simply used `GameService` from a usual game (used in a console standalone app) which accepts data from and responds to HTTP or WS layer directly.
	2. `GameService` supports mapping to other set of types using `TypeConversionGameServiceDecorator` (`ClientGameServiceCodec`, `ServerGameServiceCodec`). Meaning, if you have a `GameService` which works with domain types, mapping allows you to shift `GameService` to DTO types with validation support. For example, on the server side, `GameService` accepts DTO types, convert them to domain types with validation and submits to domain `GameService` which it decorates. The same for the client (receive DTO from the server, convert to domain and work with the domain).
	3. The contract, which is implemented on both, client and server side, is `GuessGameApi`. It is kind of remoting abstraction. Through `GuessGameApi` the client sends data to the server and receives data from it, and through `GuessGameApi` the server receives data from the client and responds back to it.
	4. `GuessGameApi` also has a decorator, which does not allow to overload the server with the requests by minimizing the possibility of sending muliple guesses until getting the feedback. Sequential/serialized gaming expected from the player: guess - feedback - guess - feedback - guess .... In addition, the number of games you can create on the server is limited (1000000 by default)
	5. Considering the server keeps the game state in memory, game expiration is supported in case the player does not have any activity (5 mins max between guess attempts). The slot is released on the server so other player can start and play a game.
	6. `utils`  package contains `Monitor.scala` — synchronization primitive, for blocking concurrent access to the same resource, and `StoreWithTtl.scala` — a cache with expiration. Both are used for implementation of features described in 4. and 5.
	7. `client` package contains clients and service implementations for HTTP and Web Sockets
		1. Web Socket client implementation is a bit heavy. That was done to support seamless disconnects from the server because of timeouts (server closes connection due to inactivity – 1 minute), and graceful shutdowns without logging informational (acceptable) exceptions on the server side. Web Socket implementation for `http4s` considers that `Close` is sent to the client first, and then handshaked back to the server. Not vice versa. In case the client is the initiating side of the closing, the server spits out the exception to the log. This is the reason I have not used `Supervisor`: it may cancel the connection during the resource clean up and be faster than the server, making the client initiatior of the closing. So, in most cases (except when the client is cancelled because of the player or some error) right after the sending of the last frame (game is finished) the server sends close, clients waits for it and responds back. Normally it is synced and happens blazingly fast, so there is no any noticable waiting for closing of connections (releasing of resources) on `java.net.http.HttpClient` side.
		2. Both HTTP and WS clients support error handling, and decoding errors from the server to present the to the player.
		3. Retries are done using `cats-retry`
3. `game/common/distributed/number` contains specific guess number game: you pick an interval as a subset of [0..100] and trying to guess a number thought randomly by the server. It is using all the features described above, so it automatically becomes simple and distributed console game with HTTP or HTTP + WS support.
4. `game/common/distributed/wordle` contains Wordle game implementation.
	1. It supports multilang word banks
	2. Introduce specific game-related routes in addition to generic routes, required to support specific validation and settings: `WordleRoutes.scala`
5. `server.http` can be used to study HTTP server responses (normal and error responses). WebSockets server responses are mostly the same. To connect to WebSockets by default the following url can be used: `ws://localhost:9001/ws`. WebSockets support game creation and guess messages with the same JSON schema as HTTP. No changes are required. Other requests/messages are supported via HTTP only.

## Things to Add

1. HttpClient and WebSocket client has the same error handling. When you add a new error, you need to change both clients correctly. Create `RemoteClient` which can be built from HTTP or WS client, with error handling. Or imlement error handling on `GuessGameApi` and make it available for both clients. Or find another more efficient way to keep error handling logic in a single place.
2. Make client support partial validation and accept full valiation from the server (DTO to domain conversion). For example, Wordle returns the list of available words, which is used for validation of entered words on client side. The problem is the list can be retrived from the server using 3rd party client, which allows player to use the list to find the guessed word from the list. So, basic validation can happen on the client side, but it would be nice if a full validation (word validation in this case – does such word exists/supported by the server?) happens on the server side only.
3. Add logging and debug logs

## Licenses

1. Russian words were created from this dictionary: https://dict.ruslang.ru/freq.php (http://dict.ruslang.ru/Freq2011.zip) :: Электронная версия издания: О. Н. Ляшевская, С. А. Шаров, Частотный словарь современного русского языка (на материалах Национального корпуса русского языка). М.: Азбуковник, 2009.
2. Polish words were created from this dictionary: https://github.com/ipipan/kwjp100-varia (https://github.com/ipipan/kwjp100-varia/blob/main/freqlists/kwjp100-slowa-lemma-all.csv.gz) :: CC-BY 4.0
