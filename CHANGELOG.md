# Changelog

All notable changes to Netypact are recorded here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow [Semantic Versioning](https://semver.org/spec/v2.0.0.html). Before 1.0, a minor version may break the public API.

## [Unreleased]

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

[Unreleased]: https://github.com/kushbhati/netypact/commits/main
