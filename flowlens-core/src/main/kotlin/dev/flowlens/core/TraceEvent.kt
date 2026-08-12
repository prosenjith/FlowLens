@file:OptIn(ExperimentalFlowLensApi::class)

package dev.flowlens.core

/**
 * An immutable observation from one collection of a traced Flow.
 *
 * Events for a collector form `CollectorStarted`, zero or more [Emission] events, and at most one
 * terminal event. The terminal events are [CollectorCompleted], [CollectorFailed], and
 * [CollectorCancelled]. A collection that is still active has no terminal event.
 *
 * Values emitted by the Flow are deliberately absent from the v0.1 event model.
 */
@ExperimentalFlowLensApi
public sealed interface TraceEvent {
    /** Identifies the traced wrapper that produced this event. */
    public val flowId: FlowId

    /** Human-readable name supplied when the Flow was traced. */
    public val flowName: String

    /** Identifies the individual collection that produced this event. */
    public val collectorId: CollectorId

    /**
     * Recording-session-scoped observation order, starting at one.
     *
     * Event producers must assign unique, strictly increasing values before submission to a
     * recorder. This establishes display and storage order but does not claim causal ordering
     * between concurrent coroutines.
     */
    public val sequence: Long

    /**
     * A monotonic clock reading in nanoseconds.
     *
     * Only differences between readings from the same tracing session are meaningful. This value
     * is not wall-clock time.
     */
    public val timestampNanos: Long
}

/** Records that collection of a traced Flow is about to begin. */
@ExperimentalFlowLensApi
public data class CollectorStarted(
    override val flowId: FlowId,
    override val flowName: String,
    override val collectorId: CollectorId,
    override val sequence: Long,
    override val timestampNanos: Long,
) : TraceEvent {
    init {
        validateCommonFields(flowName, sequence)
    }
}

/**
 * Records that a value crossed the tracing boundary before it was forwarded downstream.
 *
 * This event does not imply that downstream processing completed successfully. [emissionIndex]
 * starts at one independently for each collector. The emitted value is not retained.
 */
@ExperimentalFlowLensApi
public data class Emission(
    override val flowId: FlowId,
    override val flowName: String,
    override val collectorId: CollectorId,
    override val sequence: Long,
    override val timestampNanos: Long,
    public val emissionIndex: Long,
) : TraceEvent {
    init {
        validateCommonFields(flowName, sequence)
        require(emissionIndex > 0) { "Emission index must be positive." }
    }
}

/** Records that collection returned normally after all observed emissions were forwarded. */
@ExperimentalFlowLensApi
public data class CollectorCompleted(
    override val flowId: FlowId,
    override val flowName: String,
    override val collectorId: CollectorId,
    override val sequence: Long,
    override val timestampNanos: Long,
) : TraceEvent {
    init {
        validateCommonFields(flowName, sequence)
    }
}

/**
 * Records that collection terminated with a non-cancellation exception.
 *
 * [exceptionType] is the exception's qualified type name. The exception instance, message, stack
 * trace, and cause chain are not retained. This event describes the collection boundary and does
 * not claim whether the exception originated upstream or downstream.
 */
@ExperimentalFlowLensApi
public data class CollectorFailed(
    override val flowId: FlowId,
    override val flowName: String,
    override val collectorId: CollectorId,
    override val sequence: Long,
    override val timestampNanos: Long,
    public val exceptionType: String,
) : TraceEvent {
    init {
        validateCommonFields(flowName, sequence)
        require(exceptionType.isNotBlank()) { "Exception type must not be blank." }
    }
}

/**
 * Records that collection terminated with a cancellation exception.
 *
 * The event records cancellation as an observed fact and does not infer its cause.
 */
@ExperimentalFlowLensApi
public data class CollectorCancelled(
    override val flowId: FlowId,
    override val flowName: String,
    override val collectorId: CollectorId,
    override val sequence: Long,
    override val timestampNanos: Long,
) : TraceEvent {
    init {
        validateCommonFields(flowName, sequence)
    }
}

private fun validateCommonFields(flowName: String, sequence: Long) {
    require(flowName.isNotBlank()) { "Flow name must not be blank." }
    require(sequence > 0) { "Sequence must be positive." }
}
