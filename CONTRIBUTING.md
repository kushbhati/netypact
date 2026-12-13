# Contributing to Netypact

Thanks for helping. Bug reports, fixes and ideas are all welcome.

## Before you start

- **Bugs:** open an issue. Include the Netypact, Kotlin and Ktor versions, the platform, and the smallest contract that shows the problem.
- **Features or API changes:** open an issue first. Every public declaration is something users depend on, so agree on the shape before writing code.
- **Security issues:** don't open a public issue. Follow [SECURITY.md](SECURITY.md).

## Building

You need JDK 21. The Gradle wrapper fetches everything else.

```bash
./gradlew check
```

`check` compiles every target, runs the processor tests and checks the public API. On macOS it also builds the iOS targets. On other systems those are skipped.

## Public API changes

Each module records its public API under `<module>/api/`. `check` fails if the code no longer matches the record. If you changed the API on purpose, update the record and commit it with your change:

```bash
./gradlew updateKotlinAbi
```

The diff in `api/` is what reviewers read to see what changed for users. Keep it as small as the change allows.

## Code style

- Follow the [Kotlin coding conventions](https://kotlinlang.org/docs/coding-conventions.html) and the style of the surrounding code.
- A comment explains *why*, not *what*. If the code reads clearly on its own, it doesn't need one.
- The processor fails a bad contract with a clear compile error, never with broken generated code. When you add a check, add a test in `OperationProcessorTest` that shows the error.
- Don't add new dependencies to `netypact-core`. It ships to every target and every consumer.

## Pull requests

- Keep each PR to one change, and write a commit message that says what changed and why.
- Add a line under `## [Unreleased]` in [CHANGELOG.md](CHANGELOG.md) for anything users will notice.
- CI runs `./gradlew check` on every PR. It has to pass before a merge.

## License

By contributing, you agree that your contributions are licensed under the [Apache License 2.0](LICENSE), the same as the rest of the project.
