package ru.privateserver.ksl.std.concurrent

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class KSLBoundedExecutorTest {
    @Test
    fun `bounded queue rejects excess work without blocking submitter`() {
        val executor = KSLBoundedExecutor(threads = 1, queueCapacity = 1)
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        try {
            val running = executor.submit {
                started.countDown()
                release.await()
                1
            }
            assertTrue(started.await(2, TimeUnit.SECONDS))

            val queued = executor.submit { 2 }
            val rejected = executor.submit { 3 }

            assertTrue(rejected.isCompletedExceptionally)
            release.countDown()
            assertEquals(1, running.get(2, TimeUnit.SECONDS))
            assertEquals(2, queued.get(2, TimeUnit.SECONDS))
        } finally {
            release.countDown()
            executor.shutdown(2, TimeUnit.SECONDS)
        }
    }

    @Test
    fun `close stops accepting new work`() {
        val executor = KSLBoundedExecutor(threads = 1, queueCapacity = 1)
        executor.close()
        assertTrue(executor.isShutdown)
        assertTrue(executor.submit { 1 }.isCompletedExceptionally)
    }
}
