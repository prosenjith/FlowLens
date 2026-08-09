# FlowLens — Codex Engineering Instructions

## Project

FlowLens is a development-time observability toolkit for Kotlin Flow.

Its purpose is to help Kotlin and Android developers understand how values move through Flow pipelines and make difficult reactive behavior easier to diagnose.

FlowLens should eventually help developers reason about:

- Flow emissions
- collectors and collection lifecycles
- completion
- failures
- cancellation
- execution timing
- repeated upstream work
- `stateIn()` / `shareIn()` lifecycles
- operator execution and value lineage

The project is Kotlin-first. Android is the first supported consumer platform, not the foundation of the core tracing model.

## Required Reading

Before making architectural or public-API changes, read:

- `docs/RFC-001-flowlens-vision.md`
- `docs/MVP.md`
- `docs/ARCHITECTURE.md`

The RFC defines product intent. `MVP.md` defines current scope. `ARCHITECTURE.md` defines module boundaries and dependency rules.

If these documents conflict, apply this priority:

1. Explicit user instruction in the current task
2. `docs/MVP.md`
3. `docs/ARCHITECTURE.md`
4. `docs/RFC-001-flowlens-vision.md`

## Current Development Stage

FlowLens is in the v0.1 discovery and technical-spike stage.

The immediate goal is not to build the complete product. The immediate goal is to prove that useful Flow lifecycle information can be captured reliably with a small, understandable API and acceptable overhead.

Do not implement roadmap features unless explicitly requested.

## Engineering Principles

1. Keep the core Kotlin-first.
2. Core modules must not depend on Android APIs.
3. Android-specific functionality belongs in Android-specific modules.
4. Prefer simple, explicit APIs over reflection or hidden magic in v0.1.
5. Prefer immutable domain models.
6. Keep the public API intentionally small.
7. Do not introduce dependencies without clear justification.
8. Avoid speculative abstractions.
9. Write tests for behavior before adding presentation layers.
10. Treat runtime overhead as a first-class concern.
11. Treat privacy and value capture as first-class concerns.
12. Prefer deterministic behavior that can be tested on the JVM.
13. Preserve coroutine cancellation semantics.
14. Never swallow `CancellationException`.
15. Avoid global mutable state unless explicitly justified and documented.

## Scope Rules

Only implement capabilities listed in `docs/MVP.md` unless explicitly requested.

For v0.1, do not independently add:

- compiler plugins
- Kotlin compiler extensions
- KSP
- bytecode instrumentation
- Android Studio plugins
- IntelliJ plugins
- Perfetto integration
- remote telemetry
- production analytics
- AI debugging
- automatic arbitrary operator instrumentation
- Kotlin Multiplatform support

## Module Boundaries

The initial repository should converge on:

```text
samples:android-app
        |
        v
flowlens-runtime
        |
        v
flowlens-core
```

### `flowlens-core`

Must remain platform-independent Kotlin/JVM.

It may contain concepts such as:

- `FlowId`
- `CollectorId`
- `TraceEvent`
- trace metadata
- trace configuration abstractions
- value snapshot abstractions
- clock abstractions where useful

It must not depend on:

- `android.*`
- `androidx.*`
- Compose
- Activity
- Fragment
- ViewModel
- Lifecycle
- Android `Context`

### `flowlens-runtime`

Must remain Kotlin/JVM for v0.1.

It may depend on:

- `flowlens-core`
- `kotlinx-coroutines-core`

It may contain:

- Flow tracing extensions
- trace recording
- in-memory trace storage
- collection lifecycle observation

### `samples:android-app`

This is a consumer and testbed, not the FlowLens product itself.

It should contain intentionally simple examples that exercise Flow behavior.

## API Design Rules

Public APIs should be:

- minimal
- unsurprising
- idiomatic Kotlin
- easy to remove from application code
- explicit about side effects

Prefer APIs in the spirit of:

```kotlin
usersFlow.trace("UsersFlow")
```

over large manager-style APIs.

Do not finalize a public API purely for convenience during a spike. If an API is experimental, keep it internal or mark its status clearly.

Use KDoc for public APIs.

## Coroutine Rules

FlowLens must preserve normal coroutine behavior.

When tracing:

- do not change upstream execution semantics
- do not accidentally make a cold Flow hot
- do not change dispatcher behavior
- do not introduce hidden buffering unless explicitly designed
- do not suppress failures
- do not swallow cancellation
- do not create unmanaged coroutine scopes

Tests should cover normal completion, error propagation, and cancellation.

## Value Capture and Privacy

Do not serialize or persist arbitrary Flow values by default.

Flow values may contain authentication tokens, email addresses, financial information, personal data, large object graphs, or API payloads.

The default design should favor metadata and safe summaries.

Any future value-capture API should be explicit and opt-in.

## Testing Expectations

Core tracing behavior should be covered with JVM unit tests.

At minimum, when applicable, test:

- collector start
- emissions
- normal completion
- failure
- cancellation
- multiple collectors
- unique collector identity
- event ordering
- no change to emitted values
- no swallowing of exceptions
- no swallowing of cancellation

Use coroutine test utilities where appropriate.

Do not require an Android emulator for `flowlens-core` or `flowlens-runtime` tests.

## Gradle and Build Rules

Use:

- Gradle Kotlin DSL
- version catalogs where appropriate
- straightforward module configuration

Do not add custom build logic until repetition justifies it.

Do not introduce convention plugins solely for architectural appearance.

Keep the build easy for contributors to understand.

## Dependency Policy

Before adding a dependency, determine:

1. What problem does it solve?
2. Can the JDK, Kotlin, or kotlinx.coroutines already solve it?
3. Does it affect the public API?
4. Does it increase runtime overhead?
5. Does it complicate Android compatibility?

Prefer fewer dependencies.

## Architecture Decisions

Important architectural decisions should eventually be documented as ADRs under:

```text
docs/adr/
```

Examples include keeping the core platform-independent, the event-based tracing model, value-capture policy, instrumentation strategy, and storage strategy.

Do not create ADRs for trivial implementation details.

## Working With Codex

For non-trivial tasks:

1. Read the relevant documentation.
2. Inspect the current implementation before proposing changes.
3. State important assumptions.
4. Keep the change limited to the requested milestone.
5. Add or update tests.
6. Run the smallest relevant Gradle verification.
7. Report files changed, behavioral changes, tests run, unresolved risks, and deliberate deviations from the docs.

Do not silently expand scope.

## Definition of Done

A change is complete when:

- it satisfies the requested scope
- module boundaries remain valid
- relevant tests pass
- cancellation/error behavior remains correct
- no unnecessary dependency was introduced
- public API changes are intentional
- documentation is updated when the design meaningfully changes
