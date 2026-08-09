package dev.flowlens.runtime

import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class RuntimeModuleTest {
    @Test
    fun `runtime module can use coroutines on the JVM`() = runBlocking {
        assertEquals(listOf(1, 2, 3), flowOf(1, 2, 3).toList())
    }
}
