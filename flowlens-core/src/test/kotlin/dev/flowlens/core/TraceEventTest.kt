@file:OptIn(ExperimentalFlowLensApi::class)

package dev.flowlens.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TraceEventTest {
    private val flowId = FlowId(1)
    private val collectorId = CollectorId(2)

    @Test
    fun `all v0_1 event types carry collection identity and ordering metadata`() {
        val events = listOf(
            CollectorStarted(flowId, "Users", collectorId, sequence = 1, timestampNanos = 10),
            Emission(
                flowId,
                "Users",
                collectorId,
                sequence = 2,
                timestampNanos = 20,
                emissionIndex = 1,
            ),
            CollectorCompleted(flowId, "Users", collectorId, sequence = 3, timestampNanos = 30),
            CollectorFailed(
                flowId,
                "Users",
                collectorId,
                sequence = 4,
                timestampNanos = 40,
                exceptionType = "java.io.IOException",
            ),
            CollectorCancelled(flowId, "Users", collectorId, sequence = 5, timestampNanos = 50),
        )

        assertTrue(events.all { it.flowId == flowId })
        assertTrue(events.all { it.flowName == "Users" })
        assertTrue(events.all { it.collectorId == collectorId })
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), events.map(TraceEvent::sequence))
        assertEquals(listOf(10L, 20L, 30L, 40L, 50L), events.map(TraceEvent::timestampNanos))
    }

    @Test
    fun `emission contains only its per-collector index in addition to common metadata`() {
        val event = Emission(
            flowId = flowId,
            flowName = "Users",
            collectorId = collectorId,
            sequence = 2,
            timestampNanos = 20,
            emissionIndex = 3,
        )

        assertEquals(3L, event.emissionIndex)
    }

    @Test
    fun `failure retains safe type metadata`() {
        val event = CollectorFailed(
            flowId = flowId,
            flowName = "Users",
            collectorId = collectorId,
            sequence = 2,
            timestampNanos = 20,
            exceptionType = "java.io.IOException",
        )

        assertEquals("java.io.IOException", event.exceptionType)
    }

    @Test
    fun `identities must be positive`() {
        assertThrows(IllegalArgumentException::class.java) { FlowId(0) }
        assertThrows(IllegalArgumentException::class.java) { CollectorId(-1) }
    }

    @Test
    fun `flow name must not be blank`() {
        assertThrows(IllegalArgumentException::class.java) {
            CollectorStarted(flowId, " ", collectorId, sequence = 1, timestampNanos = 10)
        }
    }

    @Test
    fun `sequence must be positive`() {
        assertThrows(IllegalArgumentException::class.java) {
            CollectorCompleted(flowId, "Users", collectorId, sequence = 0, timestampNanos = 10)
        }
    }

    @Test
    fun `emission index must be positive`() {
        assertThrows(IllegalArgumentException::class.java) {
            Emission(
                flowId,
                "Users",
                collectorId,
                sequence = 1,
                timestampNanos = 10,
                emissionIndex = 0,
            )
        }
    }

    @Test
    fun `exception type must not be blank`() {
        assertThrows(IllegalArgumentException::class.java) {
            CollectorFailed(
                flowId,
                "Users",
                collectorId,
                sequence = 1,
                timestampNanos = 10,
                exceptionType = "",
            )
        }
    }
}
