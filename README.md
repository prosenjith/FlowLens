# FlowLens

FlowLens is an experimental, development-time observability toolkit for Kotlin Flow. It records a
small, privacy-safe timeline of how a named Flow is collected without turning cold Flows hot,
changing dispatchers, buffering values, or swallowing failures and cancellation.

FlowLens `0.1.0-alpha01` is an alpha candidate. The core tracing model is validated, but the
artifacts have not yet been published to a public Maven repository and the API may change before a
stable release.

## What the alpha records

- collector start
- emissions, using a per-collector index
- normal completion
- failure type (not the exception instance or message)
- cancellation
- recorder-scoped sequence numbers and monotonic timestamps

FlowLens does **not** retain emitted values, exception messages, stack traces, cancellation causes,
or any arbitrary application payload.

## Example

```kotlin
import dev.flowlens.core.ExperimentalFlowLensApi
import dev.flowlens.runtime.InMemoryTraceRecorder
import dev.flowlens.runtime.trace
import kotlinx.coroutines.flow.flowOf

@OptIn(ExperimentalFlowLensApi::class)
suspend fun main() {
    val recorder = InMemoryTraceRecorder(capacity = 1_000)

    flowOf(1, 2, 3)
        .trace("Numbers", recorder)
        .collect { value ->
            println(value)
        }

    recorder.snapshot().forEach(::println)
}
```

The experimental API currently requires an explicit recorder. One traced wrapper has one stable
Flow identity, while each collection receives a distinct collector identity.

## Using the alpha candidate

Until the artifacts are published, clone the repository and depend on the included Gradle modules:

```kotlin
dependencies {
    implementation(project(":flowlens-runtime"))
}
```

The reserved publication coordinates are:

```kotlin
dependencies {
    implementation("io.github.prosenjith:flowlens-runtime:0.1.0-alpha01")
}
```

Do not use those external coordinates until a matching release announcement confirms they are
available from Maven Central. `flowlens-runtime` exposes the required
`flowlens-core` dependency transitively.

## Build and verify

The Gradle build requires JDK 17 or newer and targets JVM 11 for the library bytecode.

```text
./gradlew :flowlens-core:test :flowlens-runtime:test
./gradlew :samples:android-app:assembleDebug
./gradlew build
```

To inspect the generated Maven metadata and publication artifacts:

```text
./gradlew :flowlens-core:generatePomFileForMavenPublication \
  :flowlens-runtime:generatePomFileForMavenPublication \
  :flowlens-core:assemble :flowlens-runtime:assemble
```

## Android sample

`samples:android-app` contains four manual scenarios:

- finite Flow
- failed Flow
- cancelled Flow
- the same cold Flow collected twice

The app renders trace events as text in its UI and does not send them to Logcat, disk, or the
network.

## Performance and limitations

Tracing has a material observer effect in synthetic high-frequency and contended workloads. The
current implementation is conditionally accepted only for explicit development-time tracing. It
is not approved for production telemetry or automatic instrumentation.

The alpha does not provide operator-level lineage, value capture, shared-Flow lifecycle analysis,
automatic instrumentation, an Android viewer library, persistence, or remote telemetry. See the
[MVP outcome](docs/MVP.md#14-v01-validation-outcome),
[benchmark report](docs/benchmarks/v0.1-trace-overhead.md), and
[technical risk register](docs/TECHNICAL-RISKS.md) for the evidence and remaining risks.

## Project structure

```text
samples:android-app
        |
        v
flowlens-runtime
        |
        v
flowlens-core
```

`benchmarks` is a validation-only JVM application and is not a published library.

## Release status

The technical v0.1 MVP is complete. Public-alpha packaging is in progress. The release checklist
is documented in [docs/RELEASING.md](docs/RELEASING.md).

## License

FlowLens is licensed under the [Apache License 2.0](LICENSE).
