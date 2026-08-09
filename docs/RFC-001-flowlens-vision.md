# RFC-001: FlowLens — Runtime Observability for Kotlin Flow

**Status:** Draft  
**Project:** FlowLens  
**Version:** 0.1 Vision  
**Audience:** Kotlin/Android developers and future contributors

## 1. Summary

FlowLens is a proposed development-time observability toolkit for Kotlin Flow.

Its purpose is to help developers understand how values move through reactive Flow pipelines and why a program reached a particular state.

Rather than focusing primarily on coroutine stack inspection, FlowLens aims to expose the logical lifecycle of a Flow:

```text
source
  |
  v
emission
  |
  v
operators
  |
  v
collector
  |
  v
application state
```

The long-term product should help answer questions such as:

- Where did this value come from?
- Which Flow caused this combined state to emit?
- Why was this operation cancelled?
- How many collectors are attached?
- Did multiple collectors repeat cold upstream work?
- Why did a shared Flow restart?
- Which pipeline stage was slow?
- How did this value eventually reach the UI?

## 2. Problem

Kotlin Flow makes asynchronous and reactive application code expressive, but complex Flow pipelines can become difficult to reason about during debugging.

A typical Android application may contain:

```text
Network / Database
        |
        v
Repository
        |
        v
Use Case
        |
        v
ViewModel
        |
        v
StateFlow
        |
        v
Compose UI
```

Individual pipelines can include operators such as:

```kotlin
query
    .debounce(300)
    .distinctUntilChanged()
    .flatMapLatest(repository::search)
    .combine(settingsRepository.settings)
    .map(::toUiState)
    .stateIn(...)
```

When behavior becomes unexpected, developers often resort to temporary logging, breakpoints, manual coroutine inspection, reading several layers of code, or temporary `onEach` operators.

These techniques work, but they do not provide a coherent execution history of the reactive pipeline.

## 3. Product Statement

> FlowLens is a development-time observability toolkit that records and visualizes how values propagate through Kotlin Flow pipelines.

FlowLens should be positioned as **Flow observability and execution tracing**, not as a replacement for the Kotlin Coroutine Debugger.

```text
Coroutine debugger:
"What are my coroutines doing right now?"

FlowLens:
"How did this value move through my reactive pipeline,
and why did the application reach this state?"
```

## 4. Target Users

Primary users are Kotlin and Android developers working with Kotlin Coroutines, Flow, StateFlow, SharedFlow, repositories, ViewModels, Room, Retrofit, Compose, and reactive UI state.

The first supported consumer platform should be Android. However, FlowLens core concepts should remain independent of Android because `Flow` belongs to `kotlinx.coroutines`, not the Android framework.

## 5. Core Developer Scenarios

### 5.1 Duplicate upstream work

A developer opens one screen and observes that `getProfile()` performs multiple network requests.

They need to determine how many collectors exist, whether each collector triggered a separate cold Flow execution, where those collectors originated, and whether upstream work was duplicated.

Potential future insight:

```text
ProfileFlow

Collector #1
  -> upstream execution #1

Collector #2
  -> upstream execution #2

Potential issue:
cold Flow collected multiple times
```

### 5.2 `flatMapLatest` cancellation

A search screen contains:

```kotlin
query
    .debounce(300)
    .flatMapLatest(repository::search)
```

The developer wants to know which query started an operation, which later query caused cancellation, how long the cancelled operation ran, and whether cancellation was expected.

### 5.3 Unexpected `combine()` emissions

A screen combines multiple Flows into a `DashboardState`. The UI emits again, and the developer wants to know which input changed.

### 5.4 `stateIn()` / `shareIn()` lifecycle

A shared Flow appears to restart after navigation. The developer wants a subscriber and upstream lifecycle timeline.

### 5.5 Slow Flow stage

A transformation such as `transactions.map(::calculateStatistics)` performs expensive work. A future FlowLens diagnostic could expose duration and execution context.

## 6. Goals

### Near-term goals

1. Prove that useful Flow lifecycle events can be captured reliably.
2. Represent tracing data using a small, coherent domain model.
3. Preserve normal Flow and coroutine semantics.
4. Provide a minimal developer-facing tracing API.
5. Validate the idea using real debugging scenarios.
6. Measure tracing overhead.
7. Keep value capture privacy-safe by default.

### Long-term goals

Potential future capabilities include operator-level execution tracing, collector lineage, cancellation attribution, shared-flow lifecycle visualization, duplicate-work detection, timing diagnostics, Android debug UI, interactive graphs, source navigation, automatic instrumentation, and IDE integration.

These are roadmap possibilities, not v0.1 requirements.

## 7. Non-Goals for v0.1

FlowLens v0.1 will not attempt to provide:

- Android Studio or IntelliJ plugins
- automatic bytecode instrumentation
- Kotlin compiler plugins
- KSP-based instrumentation
- production monitoring
- remote telemetry
- cloud trace storage
- AI-generated debugging advice
- Perfetto integration
- automatic tracing of all standard Flow operators
- Kotlin Multiplatform support

## 8. MVP Hypothesis

> A simple execution history containing collector lifecycle, emissions, completion, failure, cancellation, and timing is useful enough to improve debugging of Kotlin Flow.

The MVP should test this hypothesis before substantial investment in automatic instrumentation or IDE tooling.

## 9. Initial Conceptual Model

```text
Flow execution
      |
      v
TraceEvent
      |
      v
TraceRecorder
      |
      v
TraceStore
      |
      v
Developer representation
```

Possible initial events:

```text
FlowCreated
CollectorStarted
Emission
CollectorCompleted
CollectorCancelled
CollectorFailed
```

Exact semantics should be validated during the technical spike before the public API is stabilized.

## 10. Privacy Principle

Flow values may contain tokens, email addresses, financial data, PII, API payloads, or large object graphs.

> FlowLens must not serialize arbitrary Flow values by default.

Value capture, if supported, should be explicitly opt-in and preferably based on developer-provided safe snapshots.

## 11. Performance Principle

FlowLens must avoid significantly changing the behavior it observes.

Important concerns include CPU overhead, memory allocation, event retention, synchronization cost, impact on dispatchers, accidental buffering, and altered cancellation semantics.

Performance should be measured, not assumed.

## 12. Major Technical Risks

### R1 — Operator visibility
Can FlowLens eventually observe operators such as `map`, `combine`, and `flatMapLatest` without replacing every operator with a custom API?

### R2 — Cancellation attribution
Can cancellation be associated with a useful developer-facing cause rather than merely recording a `CancellationException`?

### R3 — Runtime overhead
How much runtime cost does tracing introduce?

### R4 — Value safety
How can values be represented safely without leaking sensitive information or retaining large object graphs?

### R5 — Android runtime constraints
What future instrumentation mechanisms are viable under ART?

### R6 — Coroutine and collector identity
How reliably can Flow execution events be associated with collectors, jobs, and scopes?

### R7 — Compatibility
How stable can instrumentation remain across Kotlin and kotlinx.coroutines versions?

## 13. Success Criteria for the Technical Spike

The initial concept should be considered promising if:

1. A developer can attach tracing to a Flow with minimal code.
2. Collection start can be recorded.
3. Emissions can be recorded without changing emitted values.
4. Normal completion can be distinguished from failure and cancellation.
5. Multiple collectors can be distinguished.
6. Cancellation is not swallowed or semantically changed.
7. Trace output is understandable without knowing FlowLens internals.
8. At least two realistic debugging scenarios become materially easier to diagnose.
9. Runtime overhead can be measured.
10. Sensitive values are not captured by default.

## 14. Open Questions

- What is the best identity model for a Flow?
- Is a Flow instance itself a meaningful identity?
- Should upstream executions be identified separately from collectors?
- What event ordering guarantees can FlowLens provide?
- What timing precision is useful?
- What should happen when trace storage reaches capacity?
- What metadata can be captured without reflection?
- How should cancellation reasons be represented?
- Which APIs should remain internal during the spike?

## 15. Recommended Development Sequence

```text
RFC
 |
 v
technical feasibility spike
 |
 v
trace domain model
 |
 v
runtime recorder
 |
 v
JVM tests
 |
 v
Android sample scenarios
 |
 v
evaluate usefulness
 |
 v
developer UI
 |
 v
operator diagnostics
 |
 v
automatic instrumentation research
```

## 16. Decision

Proceed with a small Kotlin/JVM technical spike focused on Flow collection lifecycle, emissions, completion, failure, cancellation, event recording, and tests.

Android should be used as the first real consumer through a sample application, while the tracing core remains independent of Android.
