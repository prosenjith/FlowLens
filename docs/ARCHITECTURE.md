# FlowLens Architecture

## 1. Purpose

This document defines the initial architectural boundaries for FlowLens v0.1.

The architecture is deliberately small. The goal is to support a clean technical spike without prematurely committing to compiler plugins, bytecode instrumentation, IDE tooling, or a large module graph.

## 2. Architectural Principle

FlowLens should be **Kotlin-first with Android as the first consumer platform**.

Kotlin Flow is provided by `kotlinx.coroutines` and is not inherently an Android abstraction.

Therefore, the tracing model and runtime should remain independent of Android for as long as practical.

## 3. Initial Module Structure

```text
FlowLens/
|
|-- flowlens-core/
|
|-- flowlens-runtime/
|
`-- samples/
    `-- android-app/
```

Dependency direction:

```text
samples:android-app
        |
        v
flowlens-runtime
        |
        v
flowlens-core
```

Dependencies must flow downward only.

The repository also contains a validation-only `benchmarks` JVM application. It depends on
`flowlens-runtime`, is not part of the published product module graph, and must not become a runtime
dependency of any FlowLens library or sample:

```text
benchmarks -> flowlens-runtime -> flowlens-core
```

## 4. `flowlens-core`

### Responsibility

`flowlens-core` defines the platform-independent tracing domain.

Potential responsibilities:

- trace event model
- Flow identity
- collector identity
- trace metadata
- safe value-snapshot abstractions
- configuration models
- clock/time abstractions if needed for testability

### Allowed dependencies

Prefer only the Kotlin standard library.

If core does not require `kotlinx.coroutines`, do not add it merely because FlowLens is about Flow.

### Forbidden dependencies

`flowlens-core` must not depend on:

```text
android.*
androidx.*
Compose
Activity
Fragment
ViewModel
Lifecycle
Context
```

## 5. `flowlens-runtime`

### Responsibility

`flowlens-runtime` implements the v0.1 tracing behavior.

Potential responsibilities:

- `Flow<T>.trace(...)`
- collector identity creation
- trace event recording
- in-memory storage
- completion/failure/cancellation observation
- optional snapshot integration

### Dependencies

Expected:

```text
flowlens-core
kotlinx-coroutines-core
```

### Platform

For v0.1, this should remain a Kotlin/JVM library and must not require Android.

### Key rule

Tracing must behave like transparent observation.

The wrapper must not deliberately change values, ordering, cold/hot semantics, dispatcher, retry behavior, exception behavior, or cancellation behavior.

## 6. `samples:android-app`

The Android sample application is the first realistic FlowLens consumer.

It should:

- depend on `flowlens-runtime`
- demonstrate the developer API
- contain controlled Flow scenarios
- expose behavior that can be used during manual testing

The sample application must not contain core FlowLens implementation logic.

## 7. Why Not an Android Library for Core?

An Android Library module is appropriate when code requires Android-specific resources, manifests, Context, lifecycle APIs, Compose UI, or Android components.

The FlowLens tracing model does not require these.

Keeping core and runtime as Kotlin/JVM libraries provides faster JVM tests, clearer boundaries, less Android coupling, possible reuse outside Android, and easier reasoning about Flow semantics.

## 8. Future Module Candidates

These may be introduced later if real functionality requires them:

### `flowlens-android`

Possible responsibilities:

- Android lifecycle integration
- debug-only initialization
- Android metadata
- process/application integration

### `flowlens-compose`

Possible responsibilities:

- Compose-based trace viewer
- event timeline
- Flow list
- collector inspection
- debugging UI

### `flowlens-export`

Possible responsibilities:

- trace export
- JSON representation
- interoperability

### `flowlens-gradle-plugin`

Possible responsibilities:

- build-time configuration
- future instrumentation
- debug/release integration

### `flowlens-studio-plugin`

Possible responsibilities:

- Android Studio / IntelliJ tool window
- source navigation
- graph visualization

Do not create these during v0.1 unless a milestone requires them.

## 9. Core Runtime Data Flow

```text
Flow
 |
 v
Tracing wrapper
 |
 +------> TraceEvent
 |           |
 |           v
 |       TraceRecorder
 |           |
 |           v
 |       TraceStore
 |
 v
Original collector
```

The collector should still receive the original values.

## 10. Trace Event Model

The event model is the architectural center of FlowLens.

Initial categories may include:

```text
CollectorStarted
Emission
CollectorCompleted
CollectorFailed
CollectorCancelled
```

Potential future categories:

```text
OperatorStarted
OperatorCompleted
UpstreamStarted
UpstreamStopped
SubscriberCountChanged
```

Do not add future events until there is a concrete use case.

Events should be immutable, ordered, testable, cheap to create, Android-independent, safe to retain, and explicit about identity.

For v0.1, the runtime reads `System.nanoTime()` directly when it creates each event. Sequence numbers
provide deterministic display and storage order; timestamps provide elapsed-time context only. A
clock abstraction is intentionally deferred because the runtime does not yet calculate durations,
apply timing thresholds, or make decisions from clock readings. Revisit clock injection when timing
becomes executable behavior rather than captured metadata, or when another runtime platform requires
a different monotonic time source.

## 11. Identity Model

FlowLens will likely need at least:

```text
FlowId
CollectorId
```

The exact meaning of `FlowId` is an open design question.

Potentially distinct concepts include logical Flow, Flow instance, upstream execution, and collector.

Do not collapse these prematurely.

## 12. Recording Abstraction

Prefer an abstraction rather than hard-wiring tracing to one store.

Conceptually:

```kotlin
interface TraceRecorder {
    fun record(event: TraceEvent)
}
```

The final interface should be selected based on tests and usage, not this illustrative shape.

For the v0.1 spike, the public `trace` extension continues to accept `InMemoryTraceRecorder`
directly. `TraceRecorder` only describes event submission; it does not currently provide the
recorder-scoped Flow, collector, and sequence allocation required by the runtime. Generalizing the
extension before that session responsibility is designed would either lose cross-wrapper identity
guarantees or expand the abstraction speculatively.

All public core and runtime declarations are marked with `ExperimentalFlowLensApi` for the alpha.
The annotation uses warning-level Kotlin opt-in so instability is compiler-visible without making
evaluation unnecessarily difficult. It does not imply that recorder generalization, event-model
expansion, or binary compatibility has been decided.

## 13. Storage

v0.1 requires only in-memory storage.

Requirements:

- no database
- no Room
- no files
- no network
- deterministic tests
- bounded retention or explicit capacity strategy

## 14. Concurrency

Trace recording may occur from different coroutine contexts.

The implementation must define and test thread safety, event ordering expectations, collector isolation, and synchronization strategy.

Avoid blocking synchronization on hot paths where practical.

## 15. Cancellation Semantics

Cancellation is a critical architectural constraint.

FlowLens must not swallow `CancellationException`.

Conceptually:

```kotlin
try {
    // collect
} catch (cancellation: CancellationException) {
    recordCancellation(...)
    throw cancellation
}
```

The exact implementation may differ.

## 16. Failure Semantics

Normal failures should remain transparent.

FlowLens may record `CollectorFailed`, but the original exception should still reach the caller unless application code handles it.

FlowLens is an observer, not an error-recovery framework.

Recorder failure precedence is explicit:

- failure while recording start, emission, or normal completion propagates unchanged
- an emission recording failure is not reported as `CollectorFailed`
- if terminal-event recording fails during application failure or cancellation, the original
  application throwable remains primary and the recorder failure is attached as suppressed
- a recorder-thrown `CancellationException` is not itself evidence that the collector was cancelled

## 17. Value Capture

Values should not be serialized automatically.

Recommended direction:

```text
Trace event
  |
  +-- structural metadata
  |
  `-- optional safe snapshot
```

Avoid automatic JSON serialization, reflection-heavy object traversal, arbitrary persistent `toString()` capture, and retaining large object references.

## 18. Public API Strategy

The public API should begin explicit and small.

Example direction:

```kotlin
flow.trace("UsersFlow")
```

Potential explicit configuration:

```kotlin
flow.trace(
    name = "UsersFlow",
    recorder = recorder
)
```

Do not optimize for zero-configuration magic during the spike.

## 19. Dependency Strategy

Prefer minimal dependencies.

Before adding a library, ask whether it is required for correctness, whether Kotlin or kotlinx.coroutines already solves the problem, whether it leaks into public API, whether it increases Android binary size, and whether it complicates compatibility.

Do not add DI frameworks, serialization frameworks, logging frameworks, or databases without a concrete milestone requiring them.

## 20. Build Structure

Use Gradle, Kotlin DSL, and a version catalog where useful.

Do not introduce `build-logic` or convention plugins until module duplication justifies them.

## 21. Testing Architecture

### `flowlens-core`

Pure JVM unit tests.

### `flowlens-runtime`

Pure JVM coroutine tests.

Important behaviors:

```text
start
emission
completion
failure
cancellation
multiple collectors
ordering
transparency
```

### Android sample

Used for demonstrations, manual debugging, and later Android-specific testing.

An emulator must not be required to validate the core runtime.

## 22. Performance Architecture

Avoid blocking I/O, reflection-heavy processing, unbounded storage, unnecessary allocation, creating a coroutine for every trace event, and hidden dispatcher switches.

After the initial implementation stabilizes, add benchmarks comparing baseline Flow execution with traced execution.

## 23. Privacy Architecture

Defaults should favor:

- no arbitrary value capture
- no network transmission
- in-memory storage
- limited retention

Production activation should not happen accidentally.

## 24. Architecture Decision Records

Important future decisions should be documented under:

```text
docs/adr/
```

Likely ADRs:

```text
ADR-001: Keep FlowLens core platform-independent
ADR-002: Use an event-based trace model
ADR-003: Do not capture arbitrary values by default
ADR-004: Instrumentation strategy
```

Only create an ADR when the decision has actually been made.

## 25. Initial Definition of Architectural Success

The architecture is healthy if:

- `flowlens-core` compiles without Android
- `flowlens-runtime` tests run without Android
- Android consumes the runtime as an external-style dependency
- Flow semantics remain intact
- public APIs stay small
- future Android UI can be added without modifying core concepts
- advanced instrumentation can be researched without rewriting the trace domain

## 26. Initial Dependency Graph

```text
+---------------------+
| samples:android-app |
+----------+----------+
           |
           v
+---------------------+
| flowlens-runtime    |
+----------+----------+
           |
           v
+---------------------+
| flowlens-core       |
+---------------------+
```

No reverse dependencies are allowed.
