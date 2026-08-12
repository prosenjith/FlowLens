@file:OptIn(dev.flowlens.core.ExperimentalFlowLensApi::class)

package dev.flowlens.runtime

import dev.flowlens.core.CollectorCancelled
import dev.flowlens.core.CollectorCompleted
import dev.flowlens.core.CollectorFailed
import dev.flowlens.core.CollectorStarted
import dev.flowlens.core.Emission
import dev.flowlens.core.TraceEvent
import dev.flowlens.core.TraceRecorder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FlowTraceTest {
    @Test
    fun `records start emissions and normal completion without changing values`() = runBlocking {
        val recorder = InMemoryTraceRecorder(capacity = 10)

        val values = flowOf(3, 1, 2)
            .trace(name = "Numbers", recorder = recorder)
            .toList()

        assertEquals(listOf(3, 1, 2), values)
        val events = recorder.snapshot()
        assertEquals(
            listOf(
                CollectorStarted::class.java,
                Emission::class.java,
                Emission::class.java,
                Emission::class.java,
                CollectorCompleted::class.java,
            ),
            events.map { it.javaClass },
        )
        assertEquals(
            listOf(1L, 2L, 3L),
            events.filterIsInstance<Emission>().map(Emission::emissionIndex),
        )
        assertTrue(events.all { it.flowName == "Numbers" })
        assertEquals((1L..5L).toList(), events.map(TraceEvent::sequence))
    }

    @Test
    fun `records failure and rethrows the original exception`() {
        val recorder = InMemoryTraceRecorder(capacity = 10)
        val failure = IllegalStateException("not retained")
        val traced = flow<Int> { throw failure }.trace("Failure", recorder)

        val thrown = assertThrows(IllegalStateException::class.java) {
            runBlocking { traced.collect() }
        }

        assertSame(failure, thrown)
        val events = recorder.snapshot()
        assertEquals(
            listOf(CollectorStarted::class.java, CollectorFailed::class.java),
            events.map { it.javaClass },
        )
        assertEquals(
            IllegalStateException::class.java.name,
            events.filterIsInstance<CollectorFailed>().single().exceptionType,
        )
        assertFalse(events.any { it is CollectorCompleted || it is CollectorCancelled })
    }

    @Test
    fun `records cancellation and rethrows the original cancellation`() {
        val recorder = InMemoryTraceRecorder(capacity = 10)
        val cancellation = CancellationException("stop")
        val traced = flow<Int> { throw cancellation }.trace("Cancelled", recorder)

        val thrown = assertThrows(CancellationException::class.java) {
            runBlocking { traced.collect() }
        }

        assertSame(cancellation, thrown)
        val events = recorder.snapshot()
        assertEquals(
            listOf(CollectorStarted::class.java, CollectorCancelled::class.java),
            events.map { it.javaClass },
        )
        assertFalse(events.any { it is CollectorCompleted || it is CollectorFailed })
    }

    @Test
    fun `sequential collections share flow identity but have distinct collector identities`() = runBlocking {
        val recorder = InMemoryTraceRecorder(capacity = 10)
        var upstreamExecutions = 0
        val traced = flow {
            upstreamExecutions += 1
            emit(upstreamExecutions)
        }.trace("Cold", recorder)

        assertEquals(listOf(1), traced.toList())
        assertEquals(listOf(2), traced.toList())

        val starts = recorder.snapshot().filterIsInstance<CollectorStarted>()
        assertEquals(2, upstreamExecutions)
        assertEquals(starts.first().flowId, starts.last().flowId)
        assertNotEquals(starts.first().collectorId, starts.last().collectorId)
    }

    @Test
    fun `separately traced wrappers receive distinct flow identities and shared sequence order`() = runBlocking {
        val recorder = InMemoryTraceRecorder(capacity = 10)
        val first = flowOf(1).trace("First", recorder)
        val second = flowOf(2).trace("Second", recorder)

        first.collect()
        second.collect()

        val events = recorder.snapshot()
        val starts = events.filterIsInstance<CollectorStarted>()
        assertNotEquals(starts.first().flowId, starts.last().flowId)
        assertEquals((1L..6L).toList(), events.map(TraceEvent::sequence))
    }

    @Test
    fun `concurrent collections receive distinct collector identities`() = runBlocking {
        val recorder = InMemoryTraceRecorder(capacity = 20)
        val traced = flow {
            emit(Unit)
            awaitCancellation()
        }.trace("Active", recorder)

        val first = launch(start = CoroutineStart.UNDISPATCHED) { traced.collect() }
        val second = launch(start = CoroutineStart.UNDISPATCHED) { traced.collect() }
        first.cancelAndJoin()
        second.cancelAndJoin()

        val starts = recorder.snapshot().filterIsInstance<CollectorStarted>()
        assertEquals(2, starts.size)
        assertNotEquals(starts.first().collectorId, starts.last().collectorId)
        assertEquals(starts.first().flowId, starts.last().flowId)
    }

    @Test
    fun `downstream failure is observed at the collection boundary and remains unchanged`() {
        val recorder = InMemoryTraceRecorder(capacity = 10)
        val failure = IllegalArgumentException("downstream")

        val thrown = assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                flowOf(1).trace("Boundary", recorder).collect { throw failure }
            }
        }

        assertSame(failure, thrown)
        assertTrue(recorder.snapshot().last() is CollectorFailed)
    }

    @Test
    fun `emission recording failure propagates without a false collection failure event`() {
        val recordingFailure = IllegalStateException("recorder unavailable")
        val recorder = FailingTraceRecorder(recordingFailure) { it is Emission }

        val thrown = assertThrows(IllegalStateException::class.java) {
            runBlocking {
                flowOf(1).traceWithRecorder(
                    name = "RecordingFailure",
                    recorder = recorder,
                    identitySource = InMemoryTraceRecorder(capacity = 10),
                ).collect()
            }
        }

        assertSame(recordingFailure, thrown)
        assertEquals(
            listOf(CollectorStarted::class.java, Emission::class.java),
            recorder.attemptedEvents.map { it.javaClass },
        )
    }

    @Test
    fun `start recording failure propagates before upstream collection`() {
        val recordingFailure = IllegalStateException("recorder unavailable")
        val recorder = FailingTraceRecorder(recordingFailure) { it is CollectorStarted }
        var upstreamStarted = false

        val thrown = assertThrows(IllegalStateException::class.java) {
            runBlocking {
                flow {
                    upstreamStarted = true
                    emit(1)
                }.traceWithRecorder(
                    name = "StartFailure",
                    recorder = recorder,
                    identitySource = InMemoryTraceRecorder(capacity = 10),
                ).collect()
            }
        }

        assertSame(recordingFailure, thrown)
        assertFalse(upstreamStarted)
        assertEquals(
            listOf(CollectorStarted::class.java),
            recorder.attemptedEvents.map { it.javaClass },
        )
    }

    @Test
    fun `recorder cancellation during emission is not reported as collector cancellation`() {
        val recordingCancellation = CancellationException("recorder cancelled")
        val recorder = FailingTraceRecorder(recordingCancellation) { it is Emission }

        val thrown = assertThrows(CancellationException::class.java) {
            runBlocking {
                flowOf(1).traceWithRecorder(
                    name = "RecorderCancellation",
                    recorder = recorder,
                    identitySource = InMemoryTraceRecorder(capacity = 10),
                ).collect()
            }
        }

        assertSame(recordingCancellation, thrown)
        assertFalse(recorder.attemptedEvents.any { it is CollectorCancelled })
    }

    @Test
    fun `failure recording failure is suppressed behind original application failure`() {
        val applicationFailure = IllegalArgumentException("application")
        val recordingFailure = IllegalStateException("recorder unavailable")
        val recorder = FailingTraceRecorder(recordingFailure) { it is CollectorFailed }

        val thrown = assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                flow<Int> { throw applicationFailure }.traceWithRecorder(
                    name = "FailurePrecedence",
                    recorder = recorder,
                    identitySource = InMemoryTraceRecorder(capacity = 10),
                ).collect()
            }
        }

        assertSame(applicationFailure, thrown)
        assertEquals(listOf(recordingFailure), thrown.suppressed.toList())
    }

    @Test
    fun `cancellation recording failure is suppressed behind original cancellation`() {
        val cancellation = CancellationException("cancelled")
        val recordingFailure = IllegalStateException("recorder unavailable")
        val recorder = FailingTraceRecorder(recordingFailure) { it is CollectorCancelled }

        val thrown = assertThrows(CancellationException::class.java) {
            runBlocking {
                flow<Int> { throw cancellation }.traceWithRecorder(
                    name = "CancellationPrecedence",
                    recorder = recorder,
                    identitySource = InMemoryTraceRecorder(capacity = 10),
                ).collect()
            }
        }

        assertSame(cancellation, thrown)
        assertEquals(listOf(recordingFailure), thrown.suppressed.toList())
    }

    @Test
    fun `completion recording failure propagates unchanged`() {
        val recordingFailure = IllegalStateException("recorder unavailable")
        val recorder = FailingTraceRecorder(recordingFailure) { it is CollectorCompleted }

        val thrown = assertThrows(IllegalStateException::class.java) {
            runBlocking {
                flowOf(1).traceWithRecorder(
                    name = "CompletionFailure",
                    recorder = recorder,
                    identitySource = InMemoryTraceRecorder(capacity = 10),
                ).collect()
            }
        }

        assertSame(recordingFailure, thrown)
    }

    @Test
    fun `blank name fails before a traced wrapper is created`() {
        val recorder = InMemoryTraceRecorder(capacity = 10)

        assertThrows(IllegalArgumentException::class.java) {
            flowOf(1).trace(" ", recorder)
        }
        assertTrue(recorder.snapshot().isEmpty())
    }

    private class FailingTraceRecorder(
        private val failure: Throwable,
        private val shouldFail: (TraceEvent) -> Boolean,
    ) : TraceRecorder {
        val attemptedEvents = mutableListOf<TraceEvent>()

        override fun record(event: TraceEvent) {
            attemptedEvents += event
            if (shouldFail(event)) throw failure
        }
    }
}
