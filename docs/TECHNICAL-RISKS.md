# FlowLens Technical Risks

**Status:** Living Document  
**Project:** FlowLens

## 1. Purpose

This document tracks technical uncertainties involving Kotlin Flow, coroutine cancellation, concurrency, runtime instrumentation, Android Runtime constraints, observability overhead, and API design.

A risk is not solved until supported by implementation evidence, tests, benchmarks, or authoritative documentation as appropriate.

## 2. Risk Rating

**Impact:** Low / Medium / High / Critical  
**Uncertainty:** Low / Medium / High

High-impact, high-uncertainty risks should be investigated before product polish.

## 3. Risk Register

| ID | Risk | Impact | Uncertainty | Status |
|---|---|---|---|---|
| R1 | Operator visibility | Critical | High | Open |
| R2 | Cancellation attribution | High | High | Open |
| R3 | Runtime overhead | High | Medium | Conditionally accepted for manual development-time v0.1 use |
| R4 | Value privacy and retention | High | Medium | Policy direction defined |
| R5 | Android Runtime instrumentation constraints | Critical | High | Open |
| R6 | Flow / collector / execution identity | High | High | Flow and collector semantics defined for v0.1 |
| R7 | Kotlin and coroutines compatibility | High | High | Open |
| R8 | Event ordering under concurrency | High | Medium | Sequence ordering defined; clock injection deferred |
| R9 | Observer effect | High | Medium | Measured; constrained to manual development-time use |
| R10 | Memory growth | High | Low | Mitigation known |
| R11 | Diagnostic false positives | Medium | High | Future |
| R12 | Public API lock-in | Medium | Medium | Concrete v0.1 recorder retained; generalization deferred |

## R1 — Operator Visibility

### Problem
A wrapper around a final Flow can observe collection and emissions but may not know that internal stages were `debounce`, `filter`, `flatMapLatest`, `map`, or `stateIn`.

### Questions
- Can standard operators be observed without replacing them?
- Is bytecode instrumentation viable?
- Is compiler integration necessary?
- Can source locations be recovered?
- How fragile is this across coroutine versions?
- What overhead is introduced?

### v0.1 Mitigation
Do not solve this in v0.1. First prove collection-level tracing is useful.

### Status
**Open — high-priority post-MVP research.**

## R2 — Cancellation Attribution

### Problem
Recording cancellation is easier than explaining why it occurred.

Potential causes include:
- `flatMapLatest` replacement
- parent Job cancellation
- ViewModel clearing
- timeout
- lifecycle changes
- explicit cancellation
- sibling failure

### Risk
The runtime may not expose enough causal information for a reliable explanation.

### Principle
Separate observed facts from inferred causes.

Example:

```text
Observed:
Job cancelled at 10:41:12.312

Correlated event:
SearchQuery emitted "android" 1 ms earlier

Interpretation:
possible flatMapLatest replacement
```

### v0.1
Record cancellation correctly. Do not attempt sophisticated causal attribution.

## R3 — Runtime Overhead

### Potential Costs
- event allocation
- IDs
- timestamps
- synchronization
- snapshots
- storage
- formatting
- UI updates

### Avoid
- blocking I/O
- expensive serialization
- unbounded queues
- reflection-heavy inspection
- coroutine creation per event
- hidden dispatcher switching

### Measurement
Benchmark baseline Flow versus traced Flow across different emission counts and concurrent collectors.

Measure:
- wall-clock time
- allocations where practical
- memory retention
- throughput

Do not promise a performance target until benchmarked.

### Current v0.1 Evidence

The JVM experiment measured approximately 14–19x slowdown for synthetic sequential Flows that
perform almost no work, and approximately 47x slowdown when four collectors contend for one
recorder. A scenario with modest application work measured 2.13x, while tracing had no
distinguishable time impact beside a one-millisecond suspension per emission. Non-suspending
sequential traced allocation was approximately 137–143 bytes per emission versus 16–19 bytes per
emission for the baseline in that environment.

These results demonstrate a material observer effect in high-frequency and contended workloads,
but support conditional acceptance for explicit development-time tracing of typical application
Flows. They do not support production or automatic instrumentation. See
[`benchmarks/v0.1-trace-overhead.md`](benchmarks/v0.1-trace-overhead.md) for the harness, environment,
results, interpretation, and limitations.

### Status

**Conditionally accepted for manual development-time v0.1 use — Android-side measurement and
contention profiling remain pre-alpha follow-up work.**

## R4 — Value Privacy and Retention

Flow values may contain tokens, PII, financial information, API payloads, or large object graphs.

### Default Policy

```text
Do not capture arbitrary values.
```

Prefer explicit safe snapshots:

```kotlin
users.trace(
    name = "Users",
    snapshot = { users -> "${users.size} users" }
)
```

### v0.1
- metadata-first
- no network transmission
- in-memory only
- value capture opt-in if introduced

## R5 — Android Runtime Instrumentation Constraints

Future automatic instrumentation may interact with:
- DEX
- ART
- R8
- desugaring
- minification
- inline functions
- Kotlin compiler output
- Android Gradle Plugin APIs

### Risk
Fragile instrumentation could create build failures, crashes, incorrect traces, or version incompatibility.

### Mitigation
Do not choose an instrumentation mechanism during MVP. Use isolated research spikes later.

Evaluate:
- correctness
- Android compatibility
- build performance
- source mapping
- maintainability
- Kotlin/coroutines compatibility
- R8 behavior

## R6 — Flow, Collector, and Execution Identity

"Flow identity" may mean:
- logical Flow
- Flow object instance
- collection
- collector
- upstream execution
- shared upstream execution

These are not equivalent.

### Initial Model
At minimum investigate:

```text
FlowId
CollectorId
```

Potential future concept:

```text
ExecutionId
```

Keep semantics narrow and documented.

### v0.1 Decision

Each call to `trace` creates a stable identity for that traced wrapper. Each collection creates a
new collector identity, so sequential and concurrent collections remain distinguishable. IDs and
event sequences are allocated by the recorder session. A collector currently corresponds to one
upstream execution for the supported cold-Flow tracing boundary; no broader claim is made for
future shared or hot Flow lifecycles.

### Status

**Defined and tested for v0.1 — execution and shared-upstream identity remain future design work.**

## R7 — Kotlin / kotlinx.coroutines Compatibility

Advanced instrumentation may depend on details that change across Kotlin, kotlinx.coroutines, compiler, or AGP versions.

### Mitigation
- prefer public APIs
- isolate version-sensitive code
- maintain compatibility tests
- document supported versions
- automate version matrices when needed
- fail safely when unsupported

### v0.1
Use public Flow/coroutine APIs and avoid coroutine internals.

## R8 — Event Ordering Under Concurrency

Different collectors can record events concurrently.

Wall-clock timestamps alone may not provide deterministic total ordering.

### Questions
- Is total ordering required?
- Is per-collector ordering enough?
- Should events have a monotonic sequence number?
- What synchronization cost would that add?

Potential model:

```text
timestamp + sequence
```

Test concurrent collectors and high-frequency emissions.

### v0.1 Decision

Use recorder-session sequence numbers for deterministic total display and storage order. Capture
`System.nanoTime()` directly as elapsed-time metadata; only differences between readings from the
same tracing session are meaningful.

Deterministic runtime clock injection is not needed for v0.1. The runtime does not calculate
durations, compare timestamps, enforce timing thresholds, or branch on clock values. Exact event
metadata and validation are covered by core event-model tests, while runtime tests cover lifecycle
and sequence ordering. Adding a clock seam now would introduce another hot-path call without
exercising additional behavior.

Revisit this decision when FlowLens derives durations or diagnostics from timestamps, needs timeout
or threshold behavior, supports another runtime platform, or otherwise makes correctness depend on
clock readings.

### Status

**Mitigated for v0.1 — sequence ordering is deterministic; clock injection is deferred until timing
becomes executable behavior.**

## R9 — Observer Effect

Instrumentation changes timing through allocation, timestamping, locking, or snapshots.

A debugging tool that changes the bug is dangerous.

### Mitigation
- minimize synchronous work
- avoid blocking
- make snapshots optional
- benchmark high-frequency flows
- document overhead
- disable production tracing by default

## R10 — Memory Growth

Long-running/high-frequency Flows can produce very large event histories.

### Mitigation
Use bounded storage.

Candidates:
- ring buffer
- global maximum count
- per-Flow limits
- configurable capacity

Questions:
- global or per-Flow capacity?
- what survives eviction?
- should dropped-event counts be recorded?

## R11 — Diagnostic False Positives

Two collectors of a cold Flow may be intentional.

### Principle
Distinguish observation, warning, and root-cause claim.

Prefer evidence:

```text
ProfileFlow had 3 concurrent collectors.
Upstream execution occurred 3 times.
```

Avoid unjustified prescriptions.

### Mitigation
- evidence-first diagnostics
- supporting events
- cautious wording
- configurable thresholds

## R12 — Public API Lock-In

Publishing a large API too early can make later improvements difficult.

### Mitigation
Before 1.0:
- keep API small
- mark experimental APIs
- avoid exposing storage internals
- avoid unnecessary interfaces
- document breaking changes
- stabilize semantics before syntax

> It is easier to add public API later than remove a bad one after adoption.

### v0.1 Decision

Keep `Flow<T>.trace(name, recorder)` coupled to `InMemoryTraceRecorder` during the spike.
`TraceRecorder` exposes event submission but not recorder-scoped Flow, collector, and sequence
allocation. Generalizing now would require a speculative session/identity abstraction or would
weaken the identity guarantees already covered by tests.

Recorder failures are fail-fast when no application throwable is already propagating. When failure
or cancellation is already terminating collection, it remains primary and a terminal-event
recording failure is attached as suppressed. Tests cover start, emission, completion, application
failure, cancellation, and recorder-thrown cancellation behavior.

### Status

**Mitigated for v0.1 — revisit recorder generalization before API stabilization.**

## 4. Risk Prioritization

Recommended order:

```text
Immediate MVP
-------------
R6  Identity semantics
R8  Event ordering
R2  Cancellation correctness
R4  Value safety
R10 Memory bounds
R3  Runtime overhead

After MVP
---------
R1  Operator visibility
R5  Android instrumentation
R7  Version compatibility

Diagnostics phase
-----------------
R11 False positives
```

R9 should be considered throughout all runtime work.

## 5. Technical Spike Strategy

For high-risk questions:

```text
Question
   |
   v
Minimal reproducible experiment
   |
   v
Tests / benchmark
   |
   v
Document findings
   |
   v
Architecture decision
```

Do not build production abstractions solely to answer a research question.

## 6. Review Process

Review this document:
- after major technical spikes
- before adopting instrumentation
- before stabilizing public APIs
- before major releases

For each risk update:

```text
Status
Evidence
Decision
Mitigation
Remaining uncertainty
```

Create an ADR when a significant architectural decision is actually made.

## 7. Current Assessment

Basic Flow lifecycle observation is sufficiently feasible to justify the v0.1 technical spike.

The largest long-term uncertainties are:

1. automatic operator visibility
2. reliable causal explanations
3. Android-compatible automatic instrumentation
4. compatibility across Kotlin/coroutines versions

These should not block the MVP.

The strategy is:

```text
prove basic tracing
      |
      v
measure usefulness
      |
      v
investigate deeper instrumentation
```
