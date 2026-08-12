@file:OptIn(dev.flowlens.core.ExperimentalFlowLensApi::class)

package dev.flowlens.sample

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.flowlens.core.CollectorCancelled
import dev.flowlens.core.CollectorCompleted
import dev.flowlens.core.CollectorFailed
import dev.flowlens.core.CollectorStarted
import dev.flowlens.core.Emission
import dev.flowlens.core.TraceEvent
import dev.flowlens.runtime.InMemoryTraceRecorder
import dev.flowlens.runtime.trace
import dev.flowlens.sample.ui.theme.FlowLensTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FlowLensTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    FlowLensSampleScreen(modifier = Modifier.padding(innerPadding))
                }
            }
        }
    }
}

@Composable
private fun FlowLensSampleScreen(modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var runningScenario by remember { mutableStateOf<Scenario?>(null) }
    var result by remember { mutableStateOf<ScenarioResult?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "FlowLens v0.1 runtime experiment",
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            text = "Run a controlled Flow and inspect the lifecycle events captured by the library.",
            style = MaterialTheme.typography.bodyMedium,
        )

        Scenario.entries.forEach { scenario ->
            ScenarioButton(
                scenario = scenario,
                running = runningScenario,
                onClick = {
                    if (runningScenario != null) return@ScenarioButton
                    runningScenario = scenario
                    result = null
                    scope.launch {
                        result = try {
                            runScenario(scenario)
                        } catch (cancellation: CancellationException) {
                            throw cancellation
                        } catch (failure: Throwable) {
                            ScenarioResult(
                                scenario = scenario,
                                events = emptyList(),
                                verification = "Unexpected sample failure: ${failure.javaClass.name}",
                            )
                        } finally {
                            runningScenario = null
                        }
                    }
                },
            )
        }

        TraceOutput(result)
    }
}

@Composable
private fun ScenarioButton(
    scenario: Scenario,
    running: Scenario?,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = running == null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(if (running == scenario) "Running ${scenario.title}…" else scenario.title)
            Text(
                text = scenario.description,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun TraceOutput(result: ScenarioResult?) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = result?.scenario?.let { "${it.title} trace" } ?: "Trace output",
                style = MaterialTheme.typography.titleMedium,
            )

            if (result == null) {
                Text("Choose a scenario to record its events.")
                return@Column
            }

            Text(
                text = result.verification,
                style = MaterialTheme.typography.bodyMedium,
            )

            if (result.events.isEmpty()) {
                Text("No trace events were recorded.")
            } else {
                val firstTimestamp = result.events.first().timestampNanos
                result.events.forEach { event ->
                    Text(
                        text = event.format(firstTimestamp),
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

private suspend fun runScenario(scenario: Scenario): ScenarioResult {
    val recorder = InMemoryTraceRecorder(capacity = 100)
    val verification = when (scenario) {
        Scenario.Finite -> runFiniteScenario(recorder)
        Scenario.Failure -> runFailureScenario(recorder)
        Scenario.Cancellation -> runCancellationScenario(recorder)
        Scenario.MultipleCollectors -> runMultipleCollectorsScenario(recorder)
    }
    return ScenarioResult(scenario, recorder.snapshot(), verification)
}

private suspend fun runFiniteScenario(recorder: InMemoryTraceRecorder): String {
    val received = mutableListOf<Int>()
    flow {
        emit(1)
        delay(250.milliseconds)
        emit(2)
    }
        .trace("FiniteNumbers", recorder)
        .collect(received::add)
    return "Collector received the original values in order: $received"
}

private suspend fun runFailureScenario(recorder: InMemoryTraceRecorder): String {
    val expected = IllegalStateException("Deliberate sample failure")
    var originalFailurePropagated = false
    try {
        flow {
            emit(1)
            throw expected
        }
            .trace("FailedNumbers", recorder)
            .collect()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (failure: IllegalStateException) {
        originalFailurePropagated = failure === expected
    }
    return "Original failure propagated unchanged: $originalFailurePropagated"
}

private suspend fun runCancellationScenario(recorder: InMemoryTraceRecorder): String = coroutineScope {
    val collection = launch {
        flow {
            emit(1)
            awaitCancellation()
        }
            .trace("CancelledNumbers", recorder)
            .collect()
    }
    delay(250.milliseconds)
    collection.cancelAndJoin()
    "Collection job cancelled: ${collection.isCancelled}"
}

private suspend fun runMultipleCollectorsScenario(recorder: InMemoryTraceRecorder): String {
    var upstreamExecutions = 0
    val traced = flow {
        upstreamExecutions += 1
        emit(upstreamExecutions)
    }.trace("RepeatedColdFlow", recorder)

    traced.collect()
    traced.collect()
    return "Two collections caused $upstreamExecutions cold upstream executions."
}

private fun TraceEvent.format(firstTimestampNanos: Long): String {
    val elapsedMicros = (timestampNanos - firstTimestampNanos) / 1_000
    val eventDescription = when (this) {
        is CollectorStarted -> "Collector #${collectorId.value} started"
        is Emission -> "Collector #${collectorId.value} emitted #$emissionIndex"
        is CollectorCompleted -> "Collector #${collectorId.value} completed"
        is CollectorFailed -> "Collector #${collectorId.value} failed ($exceptionType)"
        is CollectorCancelled -> "Collector #${collectorId.value} cancelled"
    }
    return "${sequence.toString().padStart(3, '0')}  +${elapsedMicros}µs  $eventDescription"
}

private enum class Scenario(
    val title: String,
    val description: String,
) {
    Finite("Finite Flow", "Two emissions followed by normal completion"),
    Failure("Failed Flow", "An emission followed by a propagated exception"),
    Cancellation("Cancelled Flow", "An active collection cancelled after 250 ms"),
    MultipleCollectors("Collect Cold Flow Twice", "Two collectors repeat the cold upstream work"),
}

private data class ScenarioResult(
    val scenario: Scenario,
    val events: List<TraceEvent>,
    val verification: String,
)

@Preview(showBackground = true)
@Composable
private fun FlowLensSamplePreview() {
    FlowLensTheme {
        FlowLensSampleScreen()
    }
}
