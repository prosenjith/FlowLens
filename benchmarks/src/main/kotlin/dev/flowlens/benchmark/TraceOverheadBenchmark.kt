@file:OptIn(dev.flowlens.core.ExperimentalFlowLensApi::class)

package dev.flowlens.benchmark

import com.sun.management.ThreadMXBean
import dev.flowlens.runtime.InMemoryTraceRecorder
import dev.flowlens.runtime.trace
import java.lang.management.ManagementFactory
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking

private const val WARMUP_SAMPLES = 2
private const val MEASURED_SAMPLES = 7
private const val RECORDER_CAPACITY = 4_096

@Volatile
private var checksumSink: Long = 0

/**
 * Runs a small, dependency-free overhead experiment for the v0.1 tracing boundary.
 *
 * This is deliberately a technical-spike harness rather than a general benchmarking framework.
 * Results are suitable for identifying the order of magnitude and obvious regressions, not for
 * making cross-machine performance guarantees.
 */
public fun main(): Unit = runBlocking {
    Locale.setDefault(Locale.US)
    val allocationMeter = AllocationMeter.create()
    val scenarios = listOf(
        Scenario("sequential-100", emissionsPerCollector = 100, collectors = 1, repeats = 1_000),
        Scenario("sequential-1k", emissionsPerCollector = 1_000, collectors = 1, repeats = 100),
        Scenario("sequential-10k", emissionsPerCollector = 10_000, collectors = 1, repeats = 10),
        Scenario(
            name = "application-work-1k",
            emissionsPerCollector = 1_000,
            collectors = 1,
            repeats = 10,
            workload = Workload.APPLICATION,
        ),
        Scenario(
            name = "suspending-25",
            emissionsPerCollector = 25,
            collectors = 1,
            repeats = 1,
            workload = Workload.SUSPENDING,
        ),
        Scenario(
            name = "concurrent-4x5k",
            emissionsPerCollector = 5_000,
            collectors = 4,
            repeats = 5,
            concurrent = true,
        ),
    )

    println("FlowLens v0.1 trace overhead experiment")
    println("JVM: ${System.getProperty("java.vm.name")} ${System.getProperty("java.runtime.version")}")
    println("Processors: ${Runtime.getRuntime().availableProcessors()}")
    println("Recorder capacity: $RECORDER_CAPACITY events (steady-state eviction)")
    println("Warmup/measured samples: $WARMUP_SAMPLES/$MEASURED_SAMPLES")
    println("Allocation counter: ${if (allocationMeter == null) "unavailable" else "available"}")
    println()
    println(
        "scenario | base ns/em | traced ns/em | slowdown | base M em/s | traced M em/s | " +
            "base B/em | traced B/em",
    )
    println("--- | ---: | ---: | ---: | ---: | ---: | ---: | ---:")

    scenarios.forEach { scenario ->
        val result = benchmark(scenario, allocationMeter)
        println(result.format())
    }

    // Makes all collected values observable to the JVM without including output in measurements.
    println()
    println("Checksum: $checksumSink")
}

private suspend fun benchmark(
    scenario: Scenario,
    allocationMeter: AllocationMeter?,
): BenchmarkResult {
    val upstream = createUpstream(scenario)
    val recorder = InMemoryTraceRecorder(capacity = RECORDER_CAPACITY)
    val traced = upstream.trace(name = scenario.name, recorder = recorder)

    repeat(WARMUP_SAMPLES) {
        measure(upstream, scenario, allocationMeter = null)
        measure(traced, scenario, allocationMeter = null)
    }

    val baseline = mutableListOf<Sample>()
    val tracing = mutableListOf<Sample>()
    repeat(MEASURED_SAMPLES) { sampleIndex ->
        if (sampleIndex % 2 == 0) {
            baseline += measure(upstream, scenario, allocationMeter.forScenario(scenario))
            tracing += measure(traced, scenario, allocationMeter.forScenario(scenario))
        } else {
            tracing += measure(traced, scenario, allocationMeter.forScenario(scenario))
            baseline += measure(upstream, scenario, allocationMeter.forScenario(scenario))
        }
    }
    val expectedRetainedEvents = minOf(
        RECORDER_CAPACITY.toLong(),
        (WARMUP_SAMPLES + MEASURED_SAMPLES).toLong() *
            scenario.repeats * scenario.collectors * (scenario.emissionsPerCollector + 2L),
    ).toInt()
    check(recorder.size == expectedRetainedEvents) {
        "Expected $expectedRetainedEvents retained events for ${scenario.name}, " +
            "but found ${recorder.size}."
    }

    return BenchmarkResult(
        scenario = scenario,
        baseline = baseline.median(),
        traced = tracing.median(),
    )
}

private fun createUpstream(scenario: Scenario): Flow<Int> = when (scenario.workload) {
    Workload.EMPTY -> flow {
        repeat(scenario.emissionsPerCollector) { emit(it) }
    }

    Workload.APPLICATION -> flow {
        repeat(scenario.emissionsPerCollector) { emit(applicationWork(it)) }
    }

    Workload.SUSPENDING -> flow {
        repeat(scenario.emissionsPerCollector) {
            delay(1)
            emit(it)
        }
    }
}

private suspend fun measure(
    target: Flow<Int>,
    scenario: Scenario,
    allocationMeter: AllocationMeter?,
): Sample {
    val allocatedBefore = allocationMeter?.currentThreadAllocatedBytes()
    val startedAt = System.nanoTime()
    var checksum = 0L
    repeat(scenario.repeats) {
        checksum += collect(target, scenario)
    }
    val elapsedNanos = System.nanoTime() - startedAt
    val allocatedBytes = allocationMeter?.currentThreadAllocatedBytes()?.minus(allocatedBefore ?: 0L)
    checksumSink = checksum
    val totalEmissions = scenario.totalEmissionsPerSample.toDouble()
    return Sample(
        nanosPerEmission = elapsedNanos / totalEmissions,
        bytesPerEmission = allocatedBytes?.div(totalEmissions),
    )
}

private suspend fun collect(target: Flow<Int>, scenario: Scenario): Long {
    if (!scenario.concurrent) {
        var checksum = 0L
        repeat(scenario.collectors) {
            target.collect { checksum += it }
        }
        return checksum
    }

    return coroutineScope {
        List(scenario.collectors) {
            async(Dispatchers.Default) {
                var checksum = 0L
                target.collect { checksum += it }
                checksum
            }
        }.awaitAll().sum()
    }
}

private fun AllocationMeter?.forScenario(scenario: Scenario): AllocationMeter? =
    takeUnless { scenario.concurrent }

private data class Scenario(
    val name: String,
    val emissionsPerCollector: Int,
    val collectors: Int,
    val repeats: Int,
    val concurrent: Boolean = false,
    val workload: Workload = Workload.EMPTY,
) {
    val totalEmissionsPerSample: Long = emissionsPerCollector.toLong() * collectors * repeats
}

private enum class Workload {
    EMPTY,
    APPLICATION,
    SUSPENDING,
}

private fun applicationWork(value: Int): Int {
    var result = value
    repeat(128) { step ->
        result = (result xor step) * 31 + 17
    }
    return result
}

private data class Sample(
    val nanosPerEmission: Double,
    val bytesPerEmission: Double?,
)

private fun List<Sample>.median(): Sample = Sample(
    nanosPerEmission = map(Sample::nanosPerEmission).median(),
    bytesPerEmission = mapNotNull(Sample::bytesPerEmission).takeIf(List<Double>::isNotEmpty)?.median(),
)

private fun List<Double>.median(): Double = sorted().let { values -> values[values.size / 2] }

private data class BenchmarkResult(
    val scenario: Scenario,
    val baseline: Sample,
    val traced: Sample,
) {
    fun format(): String {
        val slowdown = traced.nanosPerEmission / baseline.nanosPerEmission
        return listOf(
            scenario.name,
            baseline.nanosPerEmission.decimal(),
            traced.nanosPerEmission.decimal(),
            "${slowdown.decimal()}x",
            (1_000.0 / baseline.nanosPerEmission).decimal(),
            (1_000.0 / traced.nanosPerEmission).decimal(),
            baseline.bytesPerEmission?.decimal() ?: "n/a",
            traced.bytesPerEmission?.decimal() ?: "n/a",
        ).joinToString(" | ")
    }
}

private fun Double.decimal(): String = String.format(Locale.US, "%.2f", this)

private class AllocationMeter private constructor(
    private val bean: ThreadMXBean,
) {
    @Suppress("DEPRECATION")
    fun currentThreadAllocatedBytes(): Long = bean.getThreadAllocatedBytes(Thread.currentThread().id)

    companion object {
        fun create(): AllocationMeter? {
            val bean = ManagementFactory.getThreadMXBean() as? ThreadMXBean ?: return null
            if (!bean.isThreadAllocatedMemorySupported) return null
            if (!bean.isThreadAllocatedMemoryEnabled) {
                runCatching { bean.isThreadAllocatedMemoryEnabled = true }.getOrElse { return null }
            }
            return AllocationMeter(bean)
        }
    }
}
