package ru.privateserver.ksl.rt

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.concurrent.TimeUnit

class KSLRuntimeLoadRegressionTest {
    @Test
    fun `closing one hundred script scopes releases delayed work and captured payloads`() {
        val scheduler = KSLWorkScheduler(workers = 4, queueCapacity = 256, perScriptLimit = 8)
        val scopes = List(SCRIPT_COUNT) { index -> KSLRuntimeScope("load-test/script-$index") }

        try {
            scopes.forEachIndexed { index, scope ->
                repeat(TASKS_PER_SCRIPT) { taskIndex ->
                    val payload = ByteArray(PAYLOAD_BYTES) { (index + taskIndex).toByte() }
                    scope.own(
                        scheduler.scheduleHandle(
                            owner = scope.name,
                            delay = 1,
                            unit = TimeUnit.HOURS
                        ) {
                            payload[0] = 0
                        }
                    )
                }
                assertEquals(TASKS_PER_SCRIPT, scope.ownedResourceCount)
            }

            val beforeClose = scheduler.snapshot()
            assertEquals(SCRIPT_COUNT * TASKS_PER_SCRIPT, beforeClose.tracked)
            assertEquals(SCRIPT_COUNT * TASKS_PER_SCRIPT, beforeClose.scheduled)

            scopes.forEach(KSLRuntimeScope::close)

            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
            var afterClose = scheduler.snapshot()
            while (afterClose.tracked != 0 && System.nanoTime() < deadline) {
                Thread.yield()
                afterClose = scheduler.snapshot()
            }

            assertEquals(0, afterClose.tracked)
            assertEquals(0, afterClose.scheduled)
            assertTrue(scopes.all { it.isClosed && it.ownedResourceCount == 0 })
            assertEquals(0, afterClose.perOwner.size)
        } finally {
            scopes.forEach { runCatching { it.close() } }
            scheduler.close()
        }
    }

    companion object {
        private const val SCRIPT_COUNT = 100
        private const val TASKS_PER_SCRIPT = 2
        private const val PAYLOAD_BYTES = 64 * 1024
    }
}
