@file:OptIn(dev.flowlens.core.ExperimentalFlowLensApi::class)

package dev.flowlens.runtime

import dev.flowlens.core.CollectorId
import dev.flowlens.core.Emission
import dev.flowlens.core.FlowId
import dev.flowlens.core.TraceEvent
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class InMemoryTraceRecorderTest {
    @Test
    fun `snapshot is ordered by sequence rather than submission order`() {
        val recorder = InMemoryTraceRecorder(capacity = 3)

        recorder.record(event(sequence = 3))
        recorder.record(event(sequence = 1))
        recorder.record(event(sequence = 2))

        assertEquals(listOf(1L, 2L, 3L), recorder.snapshot().map(TraceEvent::sequence))
    }

    @Test
    fun `capacity retains events with the greatest sequences`() {
        val recorder = InMemoryTraceRecorder(capacity = 2)

        recorder.record(event(sequence = 2))
        recorder.record(event(sequence = 4))
        recorder.record(event(sequence = 1))
        recorder.record(event(sequence = 3))

        assertEquals(listOf(3L, 4L), recorder.snapshot().map(TraceEvent::sequence))
        assertEquals(2, recorder.size)
    }

    @Test
    fun `snapshot does not change after later recordings`() {
        val recorder = InMemoryTraceRecorder(capacity = 2)
        recorder.record(event(sequence = 1))
        val snapshot = recorder.snapshot()

        recorder.record(event(sequence = 2))

        assertEquals(listOf(1L), snapshot.map(TraceEvent::sequence))
        assertEquals(listOf(1L, 2L), recorder.snapshot().map(TraceEvent::sequence))
    }

    @Test
    fun `duplicate retained sequence fails without replacing the original event`() {
        val recorder = InMemoryTraceRecorder(capacity = 2)
        val original = event(sequence = 1, timestampNanos = 10)
        recorder.record(original)

        assertThrows(IllegalArgumentException::class.java) {
            recorder.record(event(sequence = 1, timestampNanos = 20))
        }
        assertEquals(listOf(original), recorder.snapshot())
    }

    @Test
    fun `capacity must be positive`() {
        assertThrows(IllegalArgumentException::class.java) { InMemoryTraceRecorder(capacity = 0) }
    }

    @Test
    fun `concurrent recording retains each event in deterministic sequence order`() {
        val eventCount = 1_000
        val recorder = InMemoryTraceRecorder(capacity = eventCount)
        val executor = Executors.newFixedThreadPool(8)

        try {
            val recordings = (1..eventCount).map { sequence ->
                executor.submit { recorder.record(event(sequence = sequence.toLong())) }
            }
            recordings.forEach { it.get() }
        } finally {
            executor.shutdown()
        }

        assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS))
        assertEquals((1L..eventCount.toLong()).toList(), recorder.snapshot().map(TraceEvent::sequence))
    }

    private fun event(
        sequence: Long,
        timestampNanos: Long = sequence * 10,
    ): Emission = Emission(
        flowId = FlowId(1),
        flowName = "Numbers",
        collectorId = CollectorId(1),
        sequence = sequence,
        timestampNanos = timestampNanos,
        emissionIndex = sequence,
    )
}
