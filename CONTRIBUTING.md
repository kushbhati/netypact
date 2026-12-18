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

- **Branch:** branch from `main` and name it `<category>/<topic>` in lowercase kebab-case, where category is `feature`, `fix`, `docs` or `chore`. For example, `feature/api-contract` or `fix/enum-query-params`.
- Keep each PR to one change.
- **Commits:** PRs are squash-merged, and the squashed commit lists every commit message in the PR. Before asking for review, arrange the branch into logical commits. Each commit is one self-contained step that builds on its own, with a message that says what changed and why. Fold fixups (typos, review feedback, forgotten files) into the commit they belong to and force-push.
- **Title:** what changes for users, as an imperative sentence in sentence case, under 70 characters, with no trailing period. For example, "Fix enum query params sent by toString", not "Use .name in Render.kt".
- **Description:** fill in the template GitHub opens with the PR. "How to review" is optional. Use it when most of the diff is mechanical.
- **Keep to this repository.** Describe the change in terms of Netypact alone. Leave out the projects that use it, other repositories, and plans made elsewhere. Testing should be steps anyone with this repository can repeat.
- Mark a PR that breaks the public API with the `breaking` label, and say how to migrate under "Breaking changes".
- Add a line under `## [Unreleased]` in [CHANGELOG.md](CHANGELOG.md) for anything users will notice.
- CI runs `./gradlew check` on every PR that changes code. It has to pass before a merge.

## License

By contributing, you agree that your contributions are licensed under the [Apache License 2.0](LICENSE), the same as the rest of the project.
