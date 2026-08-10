package dev.flowlens.runtime

import dev.flowlens.core.TraceEvent
import dev.flowlens.core.TraceRecorder
import java.util.TreeMap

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
public class InMemoryTraceRecorder(
    public val capacity: Int,
) : TraceRecorder {
    private val lock = Any()
    private val eventsBySequence = TreeMap<Long, TraceEvent>()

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

            eventsBySequence[event.sequence] = event
            if (eventsBySequence.size > capacity) {
                eventsBySequence.pollFirstEntry()
            }
        }
    }

    /** Returns an immutable-in-practice copy of the currently retained events. */
    public fun snapshot(): List<TraceEvent> = synchronized(lock) {
        eventsBySequence.values.toList()
    }
}
