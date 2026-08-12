@file:OptIn(dev.flowlens.core.ExperimentalFlowLensApi::class)

package dev.flowlens.runtime

import dev.flowlens.core.CollectorCancelled
import dev.flowlens.core.CollectorCompleted
import dev.flowlens.core.CollectorFailed
import dev.flowlens.core.CollectorStarted
import dev.flowlens.core.Emission
import dev.flowlens.core.ExperimentalFlowLensApi
import dev.flowlens.core.TraceRecorder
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
 * A recorder failure while recording start, emission, or completion propagates unchanged. If a
 * recorder fails while an application failure or cancellation is already terminating collection,
 * the application throwable remains primary and the recorder failure is attached as suppressed.
 *
 * This API is an experimental v0.1 technical spike and may change before stabilization.
 *
 * @param name non-blank human-readable name included in every event.
 * @param recorder bounded in-memory destination and recording-session identity source.
 */
@ExperimentalFlowLensApi
public fun <T> Flow<T>.trace(
    name: String,
    recorder: InMemoryTraceRecorder,
): Flow<T> = traceWithRecorder(
    name = name,
    recorder = recorder,
    identitySource = recorder,
)

internal fun <T> Flow<T>.traceWithRecorder(
    name: String,
    recorder: TraceRecorder,
    identitySource: InMemoryTraceRecorder,
): Flow<T> {
    require(name.isNotBlank()) { "Flow name must not be blank." }
    val flowId = identitySource.nextFlowId()

    return flow {
        val collectorId = identitySource.nextCollectorId()
        var emissionIndex = 0L

        recorder.record(
            CollectorStarted(
                flowId = flowId,
                flowName = name,
                collectorId = collectorId,
                sequence = identitySource.nextSequence(),
                timestampNanos = System.nanoTime(),
            ),
        )

        try {
            this@traceWithRecorder.collect { value ->
                try {
                    emissionIndex += 1
                    recorder.record(
                        Emission(
                            flowId = flowId,
                            flowName = name,
                            collectorId = collectorId,
                            sequence = identitySource.nextSequence(),
                            timestampNanos = System.nanoTime(),
                            emissionIndex = emissionIndex,
                        ),
                    )
                } catch (recordingFailure: Throwable) {
                    throw EmissionRecordingFailure(recordingFailure)
                }
                emit(value)
            }
        } catch (recordingFailure: EmissionRecordingFailure) {
            throw recordingFailure.original
        } catch (cancellation: CancellationException) {
            try {
                recorder.record(
                    CollectorCancelled(
                        flowId = flowId,
                        flowName = name,
                        collectorId = collectorId,
                        sequence = identitySource.nextSequence(),
                        timestampNanos = System.nanoTime(),
                    ),
                )
            } catch (recordingFailure: Throwable) {
                if (recordingFailure !== cancellation) {
                    cancellation.addSuppressed(recordingFailure)
                }
            }
            throw cancellation
        } catch (failure: Throwable) {
            try {
                recorder.record(
                    CollectorFailed(
                        flowId = flowId,
                        flowName = name,
                        collectorId = collectorId,
                        sequence = identitySource.nextSequence(),
                        timestampNanos = System.nanoTime(),
                        exceptionType = failure.javaClass.name,
                    ),
                )
            } catch (recordingFailure: Throwable) {
                if (recordingFailure !== failure) {
                    failure.addSuppressed(recordingFailure)
                }
            }
            throw failure
        }

        recorder.record(
            CollectorCompleted(
                flowId = flowId,
                flowName = name,
                collectorId = collectorId,
                sequence = identitySource.nextSequence(),
                timestampNanos = System.nanoTime(),
            ),
        )
    }
}

private class EmissionRecordingFailure(
    val original: Throwable,
) : RuntimeException(null, null, false, false)
