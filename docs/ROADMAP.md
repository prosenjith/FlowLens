# FlowLens Roadmap

**Status:** Draft  
**Project:** FlowLens  
**Scope:** Post-RFC development roadmap

## 1. Purpose

This roadmap defines the intended evolution of FlowLens from a small Kotlin Flow tracing experiment into a mature developer observability toolkit.

The roadmap is directional, not a commitment to implement every feature.

> Do not advance to a more complex milestone until the previous milestone has demonstrated real developer value and acceptable technical reliability.

`docs/MVP.md` remains authoritative for the current v0.1 implementation scope.

## 2. Product Direction

```text
Manual Flow tracing
        |
        v
Reliable trace model
        |
        v
Developer visualization
        |
        v
Operator-level visibility
        |
        v
Actionable diagnostics
        |
        v
Low-friction instrumentation
        |
        v
IDE-integrated Flow observability
```

FlowLens should evolve from observation to explanation.

## 3. Phase 0 — Discovery and Feasibility

### Goal
Validate that the core idea is technically feasible before building a production-quality library.

### Deliverables
- RFC
- MVP definition
- architecture document
- technical risk register
- AGENTS.md
- repository bootstrap
- technical Flow tracing experiments

### Research Areas
- Flow collection lifecycle
- exception propagation
- cancellation behavior
- collector identity
- event ordering
- concurrency
- timing
- runtime overhead
- safe value representation

### Exit Criteria
- product problem is clearly defined
- v0.1 scope is explicit
- repository architecture is agreed
- basic lifecycle tracing is feasible
- major unknowns are documented

## 4. Phase 1 — Core Tracing (`0.1.x`)

### Goal
Build the smallest useful and correct Flow tracing runtime.

### Capabilities
- named Flow tracing
- collector identity
- collector start
- emissions
- normal completion
- failures
- cancellation
- timestamps
- in-memory trace storage

Target API:

```kotlin
repository.observeUsers()
    .trace("UsersFlow")
    .collect { users ->
        // application logic
    }
```

Example trace:

```text
UsersFlow

12:31:04.001  Collector #1 started
12:31:04.123  Emission #1
12:31:05.438  Emission #2
12:31:08.229  Collector #1 cancelled
```

### Engineering Priorities
1. Correctness
2. Cancellation transparency
3. Small public API
4. Deterministic tests
5. Thread-safe recording
6. Bounded memory
7. Minimal dependencies

### Exit Criteria
- JVM tests cover lifecycle behavior
- tracing preserves Flow semantics
- multiple collectors can be distinguished
- Android sample consumes the library
- traces are useful for debugging
- initial overhead is measured

## 5. Phase 2 — Android Developer Viewer (`0.2.x`)

### Goal
Make recorded traces convenient to inspect in an Android development workflow.

Potential modules:

```text
flowlens-android
flowlens-compose
```

Candidate features:
- debug-only initialization
- traced Flow list
- collector count
- event timeline
- emission history
- error/cancellation inspection
- filtering and search

The first viewer does not need a complete operator graph.

### Exit Criteria
A developer can diagnose a basic Flow lifecycle issue without manually reading raw logs.

## 6. Phase 3 — Operator-Level Tracing (`0.3.x`)

### Goal
Move from collection-level tracing toward logical pipeline tracing.

Priority operators to research:
- `map`
- `filter`
- `onEach`
- `debounce`
- `distinctUntilChanged`
- `combine`
- `flatMapLatest`
- `stateIn`
- `shareIn`

Desired representation:

```text
SearchQuery
     |
     v
 debounce
     |
     v
distinctUntilChanged
     |
     v
flatMapLatest
     |
     v
 Repository
     |
     v
   map
     |
     v
  stateIn
```

Key research question:

> Can FlowLens provide operator visibility without forcing developers to replace standard Flow operators with FlowLens-specific equivalents?

### Exit Criteria
- operator semantics are well defined
- compatibility risk is acceptable
- overhead remains bounded
- complex pipelines become materially easier to understand

## 7. Phase 4 — Diagnostics (`0.4.x`)

### Goal
Convert trace data into actionable developer insights.

Candidate diagnostics:
- duplicate collection / repeated cold upstream work
- frequent cancellation
- slow stages
- frequent shared-flow restart

Diagnostics must be evidence-based and expose supporting events.

Prefer:

```text
ProfileFlow had 3 concurrent collectors.
Upstream execution occurred 3 times.
```

over:

```text
BUG: You forgot shareIn().
```

### Exit Criteria
- diagnostics are evidence-based
- warnings explain why they were generated
- supporting events are inspectable
- false positives are acceptable

## 8. Phase 5 — Automatic Instrumentation (`0.5.x+`)

### Goal
Reduce manual tracing code.

Potential future experience:

```kotlin
plugins {
    id("dev.flowlens")
}
```

Approaches to research:
- Gradle instrumentation
- bytecode transformation
- compiler integration
- other build-time mechanisms

Evaluate:
- Android Runtime compatibility
- Kotlin/coroutines compatibility
- incremental build performance
- runtime overhead
- source mapping
- maintainability

Do not select a mechanism before research.

## 9. Phase 6 — IDE Integration

### Goal
Provide a first-class Android Studio / IntelliJ experience.

Candidate features:
- FlowLens tool window
- live Flow list
- interactive timeline
- pipeline graph
- source navigation
- collector hierarchy
- filtering
- diagnostics panel
- trace import/export

IDE tooling should consume a stable trace model rather than define trace semantics.

## 10. Phase 7 — Broader Kotlin Support

Evaluate only after the core product is proven:
- Kotlin/JVM backend
- Compose Desktop
- Kotlin Multiplatform

This should be demand-driven.

## 11. Release Strategy

| Version | Primary Focus |
|---|---|
| `0.1.x` | Core Flow lifecycle tracing |
| `0.2.x` | Android developer viewer |
| `0.3.x` | Operator-level tracing |
| `0.4.x` | Diagnostics |
| `0.5.x+` | Automatic instrumentation |
| Later | IDE integration / broader Kotlin support |
| `1.0` | Stable public API and compatibility guarantees |

## 12. First Public Alpha

A reasonable `0.1.0-alpha01` should include:
- clear README
- deliberately selected open-source license
- `flowlens-core`
- `flowlens-runtime`
- working sample
- JVM tests
- CI
- experimental-status documentation
- at least one genuinely useful trace example

## 13. Decision Gates

At the end of every phase ask:

1. Does this solve a real developer problem?
2. Is the behavior technically reliable?
3. Is the public API understandable?
4. Is runtime/build overhead acceptable?
5. Are privacy defaults safe?
6. Is the next feature justified?
7. Are we adding complexity faster than value?

## 14. Guiding Principle

Optimize for:

```text
Useful + Correct + Understandable + Low-friction
```

not maximum feature count.
