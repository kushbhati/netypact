# Netypact

A contract-first HTTP layer for Kotlin Multiplatform.

You declare each HTTP operation once, as an annotated `fun interface`. A KSP processor turns it into a route for a Ktor server and a typed call for a Ktor client. Both ends read the path, verb, parameters and status codes from the same generated value, so they can't drift apart.

```kotlin
@ApiContract(HttpVerb.POST, "/boards/{board}/notes", success = 201)
fun interface AddNote {
    suspend fun add(
        @PathParam board: Uuid,
        @RequestHeader("X-Trace") trace: String,
        @RequestBody note: Note,
    ): Note
}
```

## Modules

| Artifact | Targets | What it holds |
|---|---|---|
| `netypact-core` | all | `@ApiContract`, `@ApiMapping`, `@ApiMapper` and the parameter annotations, `Endpoint`, `Mounter`, `ErrorResponse`, error codes, request validation helpers |
| `netypact-ksp` | KSP | The processor. For each `@ApiContract` it generates `<Name>Routable`, `<Name>Callable`, `mountRoute` overloads and a `bindCall` overload, and for each `@ApiMapping` the `mount` functions |
| `netypact-ktor-server` | JVM | `contracts`, `mountRoute` and `configureRejections` for Ktor's `StatusPages` |
| `netypact-ktor-client` | all | `bindCall` for a Ktor `HttpClient` |

All modules are published under the group `io.github.kushbhati`. The multiplatform modules target JVM, iOS (`iosX64`, `iosArm64`, `iosSimulatorArm64`), JS (browser) and Wasm (browser).

### Version floors

Netypact is built against Kotlin 2.4 but compiled at language and API level **2.2**. Projects on Kotlin 2.2 or newer can use it. It requires **Ktor 3.1.2** or newer and **kotlinx.serialization 1.11.0** or newer. Gradle resolves upward to whatever versions your build already uses.

## Setup

Keep the contracts in their own multiplatform module. Generate the bindings once, into common code, so every target and every consumer sees the same ones:

```kotlin
// contracts/build.gradle.kts
plugins {
    kotlin("multiplatform")
    kotlin("plugin.serialization")
    id("com.google.devtools.ksp")
}

kotlin {
    jvm()
    // ...your other targets

    sourceSets {
        commonMain.dependencies {
            api("io.github.kushbhati:netypact-core:0.1.0-experimental.1")
        }
        commonMain {
            kotlin.srcDir("build/generated/ksp/metadata/commonMain/kotlin")
        }
    }
}

dependencies {
    add("kspCommonMainMetadata", "io.github.kushbhati:netypact-ksp:0.1.0-experimental.1")
}

// Every target compiles the generated common sources, so all of them wait for
// the task that writes them.
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask<*>>().configureEach {
    if (name != "kspCommonMainKotlinMetadata") dependsOn("kspCommonMainKotlinMetadata")
}
```

The server depends on `netypact-ktor-server` and the client on `netypact-ktor-client`, and each depends on the contracts module.

## Declaring operations

An operation is a `fun interface` marked `@ApiContract`. It has exactly one `suspend` function, and every parameter of that function is marked with where it travels:

| Annotation | Carries | Supported types |
|---|---|---|
| `@PathParam` | a `{placeholder}` in the path | `String`, `Int`, `Long`, `Boolean`, `Double`, `kotlin.uuid.Uuid`, enums |
| `@QueryParam` | a query parameter (nullable means optional) | same as above |
| `@RequestHeader` | a request header (nullable means optional) | same as above |
| `@RequestBody` | the body, at most one per operation | any type your serializer handles |

Each annotation takes an optional wire name. If you leave it out, the parameter's own name is used. Enums are sent by `name` and read back with `valueOf`.

`@ApiContract` also sets the response status:

- `success` is the status for a normal answer. The default is 200.
- `empty` is the status when a nullable result comes back `null`. The default is 204.

These are part of the contract, because a client is written against them.

`@ApiPath` puts a shared prefix on every operation under an interface:

```kotlin
@ApiPath("/v1/orgs/{org}")
interface Orgs

@ApiContract(HttpVerb.DELETE, "/members/{member}")
fun interface RemoveMember : Orgs {
    suspend fun remove(@PathParam org: String, @PathParam member: Long)
}
// mounted at /v1/orgs/{org}/members/{member}
```

The processor rejects a mismatched contract at compile time. Examples are a placeholder with no `@PathParam`, a `@PathParam` with no placeholder, two bodies, a path not starting with `/`, or a parameter type that a URL can't carry.

## Serving

```kotlin
fun Application.module() {
    install(ContentNegotiation) { json() }
    install(StatusPages) {
        configureRejections { reason, cause -> log.info(reason, cause) }
        // your own domain exceptions go after this
    }

    routing {
        contracts {
            mountRoute<AddNote> { board, trace, note -> notes.add(board, note) }
            mountRoute(removeNote)
            mountRoute<ArchiveNote>(notesService)
        }
    }
}
```

Inside `contracts`, each contract has its own `mountRoute` overloads. An object that implements one contract mounts as `mountRoute(impl)`. A lambda needs the type argument, `mountRoute<AddNote> { ... }`, and so does an object that implements several contracts, once for each. The overloads for every contract are generated into one package, so a single `import io.github.kushbhati.netypact.mount.mountRoute` reaches all of them. Outside the block, `mountRoute(AddNoteRoutable, impl)` mounts a generated `Routable` directly.

### Mapping implementations

Instead of mounting each contract by hand, mark the `val` that holds its implementation with `@ApiMapping`, and the processor writes the mounting. The contract is read from the property's type, which is usually inferred:

```kotlin
@ApiMapping
val addNote = AddNote { board, trace, note -> notes.add(board, note) }

@ApiMapper
object ModerationRoutes {
    @ApiMapping
    val archiveNote = ArchiveNote { board, note -> notes.archive(board, note) }
}

routing {
    contracts { mountDefault() }
    authenticate("admin") {
        contracts { mount(ModerationRoutes) }
    }
}
```

Where a mapping is declared decides what mounts it:

- A top-level mapping is mounted by `mountDefault()`, generated into the package set by the KSP option `netypact.mountPackage`.
- A mapping inside a class or object marked `@ApiMapper` is mounted by `mount(thatMapper)`, generated into `io.github.kushbhati.netypact.mount` beside the `mountRoute` overloads. An object is passed by name, a class as an instance.

A mapping's type may be any implementation of a contract: a SAM constructor such as `AddNote { ... }` or `AddNote(::addNote)`, an object expression, or an object that implements several contracts, which maps each of them.

Running the processor on the server module takes KSP, and the package for `mountDefault` when there are top-level mappings:

```kotlin
plugins {
    id("com.google.devtools.ksp")
}

dependencies {
    ksp("io.github.kushbhati:netypact-ksp:0.1.0-experimental.1")
}

ksp {
    arg("netypact.mountPackage", "com.example.app")
}
```

The contracts can come from a compiled dependency. The processor rejects a misused mapping at compile time. Examples are a property whose type is not a contract, a `var`, a mapping inside a class or object that is not `@ApiMapper`, a mapper that holds no mapping, or one contract mapped twice.

`configureRejections` covers failures that happen before your implementation runs. These are unreadable bodies, unsupported media types, path or query values of the wrong shape, and the `InvalidRequestFieldException`, `UnauthenticatedException` and `ForbiddenException` types. It answers each one with an `ErrorResponse`.

## Calling

```kotlin
val client = HttpClient { install(ContentNegotiation) { json() } }
val notes = client.host("https://api.example.com")

val addNote = notes.bindCall<AddNote>()
val saved = addNote.add(board, trace = "abc", note = Note("hello"))
```

`host` sets where calls go once, and `bindCall<Contract>()` returns the contract with every call sent there. Each contract has its own `bindCall` overload, and the overloads for every contract are generated into one package, so a single `import io.github.kushbhati.netypact.call.bindCall` reaches all of them. The type argument is required, because it is the only thing that picks the overload. Its one parameter is there to keep the overloads apart, so leave it out. Outside a host, `client.bindCall(AddNoteCallable, baseUrl)` binds a generated `Callable` directly.

A non-2xx answer throws `CallRefusedException`. It carries the status code and the server's `ErrorResponse`, which is null if the body wasn't one, such as a proxy or gateway error page.

`host` and `bindCall` take two more arguments:

- `format` sets the `Accept` and `Content-Type` headers. You don't need it if your client's configuration already picks the wire format.
- `refused` throws your own exception type instead.

## Errors

Every error body from a Netypact server is an `ErrorResponse`:

```kotlin
@Serializable
data class ErrorResponse(
    val code: String,
    val message: String,
    val details: List<String>? = null,
    val correlationId: String? = null,
)
```

`code` is a `String`, not an enum, so a server can add a new code without breaking clients already shipped. Clients map it back with `CommonErrorCode.fromWire(code)` and treat `null` as a code they don't recognise. A service adds its own codes with an enum that implements `ErrorCode`.

## Status

Netypact is experimental: releases are versioned `0.x.y-experimental.N` until the API settles. The public API is tracked with Kotlin's ABI validation, and every change to it is deliberate, but it may still change between minor versions. See [CHANGELOG.md](CHANGELOG.md).

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md). To report a security issue, see [SECURITY.md](SECURITY.md).

## License

[Apache License 2.0](LICENSE)
