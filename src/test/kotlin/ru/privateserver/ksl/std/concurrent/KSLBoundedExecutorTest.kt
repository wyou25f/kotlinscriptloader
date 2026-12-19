package ru.privateserver.ksl.std.concurrent

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit

class KSLBoundedExecutorTest {
    @Test
    fun `runs submitted work and propagates task failures`() {
        val executor = KSLBoundedExecutor(threads = 2, queueCapacity = 4)
        try {
            assertEquals(42, executor.submit { 42 }.get(2, TimeUnit.SECONDS))
            val failed = executor.submit<Int> { error("expected failure") }
            assertThrows(ExecutionException::class.java) {
                failed.get(2, TimeUnit.SECONDS)
            }
        } finally {
            assertTrue(executor.shutdown(2, TimeUnit.SECONDS))
        }
    }

    @Test
    fun `rejects work instead of growing beyond its queue bound`() {
        val executor = KSLBoundedExecutor(threads = 1, queueCapacity = 1)
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        try {
            val running = executor.submit {
                started.countDown()
                release.await(2, TimeUnit.SECONDS)
                1
            }
            assertTrue(started.await(2, TimeUnit.SECONDS))
            val queued = executor.submit { 2 }
            assertEquals(1, executor.queuedTasks)
            val rejected = executor.submit { 3 }
            assertThrows(ExecutionException::class.java) {
                rejected.get(1, TimeUnit.SECONDS)
            }
            release.countDown()
            assertEquals(1, running.get(2, TimeUnit.SECONDS))
            assertEquals(2, queued.get(2, TimeUnit.SECONDS))
        } finally {
            release.countDown()
            assertTrue(executor.shutdown(2, TimeUnit.SECONDS))
        }
    }

    @Test
    fun `close stops accepting new work`() {
        val executor = KSLBoundedExecutor(threads = 1, queueCapacity = 1)
        executor.close()
        assertTrue(executor.isShutdown)
        assertFalse(executor.execute(Runnable {}))
    }

    @Test
    fun `validates thread and queue limits`() {
        assertThrows(IllegalArgumentException::class.java) { KSLBoundedExecutor(threads = 0) }
        assertThrows(IllegalArgumentException::class.java) { KSLBoundedExecutor(queueCapacity = 0) }
    }
}
