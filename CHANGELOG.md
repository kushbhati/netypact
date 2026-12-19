# Changelog

All notable changes to Netypact are recorded here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow [Semantic Versioning](https://semver.org/spec/v2.0.0.html). Before 1.0, a minor version may break the public API.

## [Unreleased]

### Added

- `Mounter` in `netypact-core`, and generated `mountRoute(api)` and `mountRoute<Contract>(api)` overloads on it for each contract, all in the package `io.github.kushbhati.netypact.mount`. A server names the contract it implements, or passes an implementation of it, instead of its generated `Routable`.
- `Route.contracts { }` in `netypact-ktor-server`, which mounts those overloads on a Ktor route.
- `@ApiMapping` and `@ApiMapper` in `netypact-core`. `@ApiMapping` marks a `val` holding an implementation of a contract, read from the property's type; `@ApiMapper` marks a class or object that holds such properties.
- `Host` in `netypact-core`, and a generated `bindCall<Contract>()` overload on it for each contract, in the package `io.github.kushbhati.netypact.call`. A client names the contract it calls instead of its generated `Callable`.
- `HttpClient.host(baseUrl, format, refused)` in `netypact-ktor-client`, which sets where calls go once for every contract bound through it.
- For each `@ApiMapper`, `netypact-ksp` generates `mount(mapper)` in `io.github.kushbhati.netypact.mount`, and for top-level mappings `mountDefault()` in the package set by the KSP option `netypact.mountPackage`. It rejects misused mappings at compile time.

### Changed

- **Breaking:** `@Api` is renamed to `@ApiContract`, and `@PathScope` to `@ApiPath`. Their arguments and behaviour are unchanged, so the rename is a find-and-replace on the annotation and its import.
- `@ApiContract` is now kept in class files (`BINARY` retention), so processors in other modules can find contracts that come from a compiled dependency.

## [0.1.0-experimental.1] - 2026-12-13

### Added

- `netypact-core`:
  - `@Api`, `@PathScope`, `@PathParam`, `@QueryParam`, `@RequestHeader` and `@RequestBody`.
  - `Endpoint`, `Routable` and `Callable`.
  - `ErrorResponse`, `ErrorCode` and `CommonErrorCode`.
  - `RequestDto` validation helpers.
  - Targets JVM, iOS, JS and Wasm.
- `netypact-ksp`:
  - Generates `<Name>Routable` and `<Name>Callable` for each `@Api` operation.
  - Checks contracts at compile time.
- `netypact-ktor-server`:
  - `mountRoute`.
  - `configureRejections` for Ktor `StatusPages`.
  - Rejection exceptions: `InvalidRequestFieldException`, `UnauthenticatedException` and `ForbiddenException`.
- `netypact-ktor-client`:
  - `bindCall`.
  - `CallRefusedException`.
  - `errorResponseOrNull`.

[Unreleased]: https://github.com/kushbhati/netypact/compare/v0.1.0-experimental.1...main
[0.1.0-experimental.1]: https://github.com/kushbhati/netypact/releases/tag/v0.1.0-experimental.1
