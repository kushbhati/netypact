# Changelog

All notable changes to Netypact are recorded here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow [Semantic Versioning](https://semver.org/spec/v2.0.0.html). Before 1.0, a minor version may break the public API.

## [Unreleased]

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
