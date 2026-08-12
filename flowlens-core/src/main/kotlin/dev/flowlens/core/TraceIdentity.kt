@file:OptIn(ExperimentalFlowLensApi::class)

package dev.flowlens.core

/**
 * Identifies one Flow wrapper created by a tracing operation.
 *
 * Repeated collections of the same traced wrapper share this identity. It does not identify the
 * upstream Flow object, a logical pipeline, or an upstream execution.
 */
@JvmInline
@ExperimentalFlowLensApi
public value class FlowId(public val value: Long) {
    init {
        require(value > 0) { "FlowId must be positive." }
    }
}

/**
 * Identifies one collection of a traced Flow wrapper.
 *
 * A new identity is required for every collection, including sequential collections.
 */
@JvmInline
@ExperimentalFlowLensApi
public value class CollectorId(public val value: Long) {
    init {
        require(value > 0) { "CollectorId must be positive." }
    }
}
