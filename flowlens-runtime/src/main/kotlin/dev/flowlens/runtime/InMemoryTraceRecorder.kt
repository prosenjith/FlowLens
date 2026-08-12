@file:OptIn(dev.flowlens.core.ExperimentalFlowLensApi::class)

package dev.flowlens.runtime

import dev.flowlens.core.CollectorId
import dev.flowlens.core.FlowId
import dev.flowlens.core.ExperimentalFlowLensApi
import dev.flowlens.core.TraceEvent
import dev.flowlens.core.TraceRecorder
import java.util.TreeMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Thread-safe, bounded in-memory storage for trace events.
 *
 * The recorder retains at most [capacity] events with the greatest sequence numbers. Snapshots are
 * returned in ascending sequence order, even when concurrent producers submit events out of order.
 * Recording an event whose sequence duplicates a retained event fails visibly.
 *
 * This recorder performs no persistence, networking, formatting, or value capture.
 *
 * @param capacity maximum number of events retained; must be positive.
 */
@ExperimentalFlowLensApi
public class InMemoryTraceRecorder(
    public val capacity: Int,
) : TraceRecorder {
    private val lock = Any()
    private val eventsBySequence = TreeMap<Long, TraceEvent>()
    private val flowIdCounter = AtomicLong()
    private val collectorIdCounter = AtomicLong()
    private val sequenceCounter = AtomicLong()

    init {
        require(capacity > 0) { "Capacity must be positive." }
    }

    /** Number of events currently retained. */
    public val size: Int
        get() = synchronized(lock) { eventsBySequence.size }

    /**
     * Records [event] atomically.
     *
     * If capacity is exceeded, the retained event with the lowest sequence is evicted. Sequence
     * uniqueness is a responsibility of the recording session; duplicates that are still retained
     * are rejected rather than replacing an existing event.
     */
    override fun record(event: TraceEvent) {
        synchronized(lock) {
            require(!eventsBySequence.containsKey(event.sequence)) {
                "Sequence ${event.sequence} is already retained."
            }

            flowIdCounter.observe(event.flowId.value)
            collectorIdCounter.observe(event.collectorId.value)
            sequenceCounter.observe(event.sequence)
            eventsBySequence[event.sequence] = event
            if (eventsBySequence.size > capacity) {
                eventsBySequence.pollFirstEntry()
            }
        }
    }

    /** Returns a detached, read-only snapshot of the currently retained events. */
    public fun snapshot(): List<TraceEvent> = synchronized(lock) {
        eventsBySequence.values.toList()
    }

    internal fun nextFlowId(): FlowId = FlowId(flowIdCounter.nextPositive("Flow ID"))

    internal fun nextCollectorId(): CollectorId =
        CollectorId(collectorIdCounter.nextPositive("Collector ID"))

    internal fun nextSequence(): Long = sequenceCounter.nextPositive("Sequence")
}

private fun AtomicLong.nextPositive(label: String): Long {
    val next = incrementAndGet()
    check(next > 0) { "$label space exhausted." }
    return next
}

private fun AtomicLong.observe(value: Long) {
    var current = get()
    while (value > current && !compareAndSet(current, value)) {
        current = get()
    }
}
