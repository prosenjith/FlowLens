package dev.flowlens.core

/**
 * Marks FlowLens APIs that are still being validated and may change without compatibility
 * guarantees before a stable release.
 *
 * Alpha consumers should opt in at the narrowest practical declaration or file scope.
 */
@MustBeDocumented
@Retention(AnnotationRetention.BINARY)
@Target(
    AnnotationTarget.CLASS,
    AnnotationTarget.CONSTRUCTOR,
    AnnotationTarget.FUNCTION,
    AnnotationTarget.PROPERTY,
    AnnotationTarget.TYPEALIAS,
)
@RequiresOptIn(
    message = "This FlowLens API is experimental and may change before a stable release.",
    level = RequiresOptIn.Level.WARNING,
)
public annotation class ExperimentalFlowLensApi
