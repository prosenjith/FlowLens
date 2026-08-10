package dev.flowlens.runtime

import dev.flowlens.core.CollectorCancelled
import dev.flowlens.core.CollectorCompleted
import dev.flowlens.core.CollectorFailed
import dev.flowlens.core.CollectorStarted
import dev.flowlens.core.Emission
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Returns a cold Flow that records collection lifecycle events in [recorder].
 *
 * Calling this function creates one stable Flow identity. Every collection receives a distinct
 * collector identity. Values cross the tracing boundary unchanged and no values are retained.
 * Failures and cancellations are recorded and then rethrown unchanged.
 *
 * This API is an experimental v0.1 technical spike and may change before stabilization.
 *
 * @param name non-blank human-readable name included in every event.
 * @param recorder bounded in-memory destination and recording-session identity source.
 */
public fun <T> Flow<T>.trace(
    name: String,
    recorder: InMemoryTraceRecorder,
): Flow<T> {
    require(name.isNotBlank()) { "Flow name must not be blank." }
    val flowId = recorder.nextFlowId()

    return flow {
        val collectorId = recorder.nextCollectorId()
        var emissionIndex = 0L

        recorder.record(
            CollectorStarted(
                flowId = flowId,
                flowName = name,
                collectorId = collectorId,
                sequence = recorder.nextSequence(),
                timestampNanos = System.nanoTime(),
            ),
        )

        try {
            this@trace.collect { value ->
                emissionIndex += 1
                recorder.record(
                    Emission(
                        flowId = flowId,
                        flowName = name,
                        collectorId = collectorId,
                        sequence = recorder.nextSequence(),
                        timestampNanos = System.nanoTime(),
                        emissionIndex = emissionIndex,
                    ),
                )
                emit(value)
            }
        } catch (cancellation: CancellationException) {
            recorder.record(
                CollectorCancelled(
                    flowId = flowId,
                    flowName = name,
                    collectorId = collectorId,
                    sequence = recorder.nextSequence(),
                    timestampNanos = System.nanoTime(),
                ),
            )
            throw cancellation
        } catch (failure: Throwable) {
            recorder.record(
                CollectorFailed(
                    flowId = flowId,
                    flowName = name,
                    collectorId = collectorId,
                    sequence = recorder.nextSequence(),
                    timestampNanos = System.nanoTime(),
                    exceptionType = failure.javaClass.name,
                ),
            )
            throw failure
        }

        recorder.record(
            CollectorCompleted(
                flowId = flowId,
                flowName = name,
                collectorId = collectorId,
                sequence = recorder.nextSequence(),
                timestampNanos = System.nanoTime(),
            ),
        )
    }
}
