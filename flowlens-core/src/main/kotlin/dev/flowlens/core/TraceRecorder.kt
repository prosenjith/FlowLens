@file:OptIn(ExperimentalFlowLensApi::class)

package dev.flowlens.core

/**
 * Receives trace events synchronously at the point where they are observed.
 *
 * Implementations may be called from different threads or coroutine contexts. Implementations
 * must document their concurrency behavior and must expose recording failures to the caller rather
 * than silently dropping an event. Intentional eviction caused by a documented retention policy is
 * not a recording failure.
 */
@ExperimentalFlowLensApi
public fun interface TraceRecorder {
    /** Records [event] or throws if it cannot be recorded according to this recorder's contract. */
    public fun record(event: TraceEvent)
}
