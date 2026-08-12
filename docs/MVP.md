# FlowLens v0.1 MVP

## 1. Objective

The v0.1 MVP exists to answer one question:

> Can FlowLens capture Flow lifecycle information in a way that is technically reliable and genuinely useful during debugging?

v0.1 is a technical validation release. It is not intended to implement the complete FlowLens vision.

## 2. Scope

The MVP should support a minimal tracing workflow such as:

```kotlin
repository.observeUsers()
    .trace("UsersFlow")
    .collect { users ->
        // application logic
    }
```

The implementation must preserve normal Flow behavior.

## 3. Required Capabilities

### 3.1 Named Flow tracing

A developer must be able to attach a human-readable trace name to a Flow.

### 3.2 Collector lifecycle

FlowLens should record when a traced Flow begins collection.

Conceptual event:

```text
CollectorStarted
```

Each concurrent or sequential collection should be distinguishable using a collector identity.

### 3.3 Emission recording

FlowLens should record each value emission as a trace event.

For v0.1, the implementation must not require arbitrary value serialization.

Conceptual event:

```text
Emission
```

### 3.4 Normal completion

FlowLens should distinguish successful completion from failure or cancellation.

Conceptual event:

```text
CollectorCompleted
```

### 3.5 Failure

If collection fails with a normal exception, FlowLens should record the failure and preserve the original exception semantics.

Conceptual event:

```text
CollectorFailed
```

### 3.6 Cancellation

FlowLens should record cancellation when technically possible without swallowing or changing coroutine cancellation.

Conceptual event:

```text
CollectorCancelled
```

`CancellationException` must continue to propagate normally.

### 3.7 Timestamps

Each event should include sufficient timestamp information to reconstruct ordering and basic timing.

### 3.8 In-memory trace storage

v0.1 should support a simple in-memory trace store.

Requirements:

- bounded or explicitly controllable retention
- deterministic behavior for tests
- no persistence requirement
- no network transmission

## 4. Example Trace

Given:

```kotlin
flow {
    emit(1)
    delay(100)
    emit(2)
}
    .trace("Numbers")
    .collect()
```

a conceptual trace may be:

```text
12:31:04.001  CollectorStarted
12:31:04.003  Emission
12:31:04.105  Emission
12:31:04.106  CollectorCompleted
```

## 5. Required Behavioral Guarantees

1. Tracing does not alter emitted values.
2. Tracing does not convert a cold Flow into a hot Flow.
3. Tracing does not introduce hidden retries.
4. Tracing does not suppress upstream failures.
5. Tracing does not swallow cancellation.
6. Tracing does not introduce unmanaged coroutine scopes.
7. Multiple collectors remain independent.
8. Trace recording failures should not silently corrupt application behavior.

For v0.1, a recorder failure during start, emission, or normal completion propagates to the caller
unchanged. If recording the terminal event fails while an application failure or cancellation is
already propagating, the application throwable remains primary and the recorder failure is attached
as a suppressed exception. A recorder failure must not be mislabeled as an application failure or
collector cancellation.

## 6. Minimum Test Matrix

### Basic collection

- records collector start
- records every emission
- records normal completion

### Failure

- records failure
- original failure still reaches the collector

### Cancellation

- records cancellation where supported
- cancellation still propagates
- no false completion event is recorded after cancellation

### Multiple collectors

- two collectors receive distinct IDs
- both lifecycles are represented

### Transparency

- traced Flow emits the same values as the original Flow
- tracing does not change ordering

### Storage

- events are stored deterministically
- retention behavior is tested if bounded

## 7. Explicit Non-Goals

Do not implement the following as part of v0.1 unless explicitly requested.

### Instrumentation

- compiler plugin
- bytecode instrumentation
- KSP
- automatic interception of standard Flow operators
- source-code rewriting

### IDE tooling

- Android Studio plugin
- IntelliJ plugin
- source-code navigation
- IDE tool windows

### Advanced visualization

- interactive operator graph
- animated pipeline visualization
- Perfetto-like timeline
- flame charts

A simple textual or basic debug representation is sufficient.

### Diagnostics

Do not yet automatically diagnose:

- duplicate cold Flow work
- slow operators
- `combine()` trigger source
- `flatMapLatest` causal cancellation
- `stateIn()` restart causes

### Platform expansion

- Kotlin Multiplatform
- iOS
- JS
- Native

### Production observability

- remote telemetry
- cloud dashboards
- analytics
- persistent trace databases
- automatic production enablement

### AI

- LLM debugging
- AI-generated suggestions
- automated root-cause explanations

## 8. Initial Modules

```text
flowlens-core
flowlens-runtime
samples:android-app
```

### `flowlens-core`

Contains platform-independent domain concepts such as IDs, `TraceEvent`, trace metadata, and configuration.

### `flowlens-runtime`

Depends on:

```text
flowlens-core
kotlinx-coroutines-core
```

Contains Flow tracing, trace recording, and in-memory storage.

### `samples:android-app`

Consumes FlowLens and provides realistic Flow scenarios.

## 9. Sample App Scenarios

Start with:

- finite Flow
- failed Flow
- cancelled Flow
- same cold Flow collected multiple times

Later add:

- `flatMapLatest`
- `combine`
- `stateIn`
- `shareIn`

## 10. Value Capture Policy

The MVP should not automatically retain arbitrary Flow values.

Preferred default:

```text
captureValues = false
```

Any value snapshot API should be explicit and developer-controlled.

## 11. Performance Expectations

The MVP should avoid:

- unbounded event retention
- expensive reflection
- heavy serialization
- blocking I/O
- hidden dispatcher switching
- unnecessary coroutine creation

Performance should be benchmarked after the basic implementation stabilizes.

## 12. Definition of Done

FlowLens v0.1 technical MVP is complete when:

- the project builds reliably
- `flowlens-core` has no Android dependency
- `flowlens-runtime` has no Android dependency
- a Flow can be manually traced using a small API
- collector start is recorded
- emissions are recorded
- normal completion is recorded
- failures are recorded without being swallowed
- cancellation remains correct
- multiple collectors can be distinguished
- tests cover primary runtime behaviors
- an Android sample consumes the library
- no sensitive value capture happens by default
- unresolved technical limitations are documented

## 13. Exit Decision

After completing the MVP, evaluate:

1. Did the trace make debugging meaningfully easier?
2. Is the runtime model reliable?
3. Is the API acceptably small?
4. Is overhead manageable?
5. Which missing capability creates the most value next?

Only then choose the next milestone.

## 14. v0.1 Validation Outcome

The v0.1 technical MVP completed its validation gate on 2026-08-12:

- the project owner manually inspected the four Android sample scenarios and confirmed the traces
  were useful enough to continue the experiment
- JVM tests cover event invariants, storage, concurrency, lifecycle transparency, recorder
  failures, and cancellation behavior
- the public tracing surface remains one experimental extension coupled to the in-memory recorder
- synthetic and representative JVM measurements establish the overhead boundary; it is
  conditionally acceptable for explicit development-time tracing, not production or automatic
  instrumentation
- recorder generalization is deferred until session identity ownership is designed
- deterministic clock injection is deferred until timestamps affect executable behavior

This completes the technical MVP, not the first public alpha. Alpha packaging now includes a
README, Apache-2.0 licensing, compiler-visible experimental API status, Maven publication metadata,
and a CI workflow. A successful first remote CI run, selection and configuration of the external
artifact repository and signing mechanism, additional machine measurements, and Android-device
performance evidence remain release-readiness work. The next product milestone must still be
selected through the exit questions above rather than assumed from the roadmap.
