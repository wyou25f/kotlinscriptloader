package ru.privateserver.ksl.rt

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class KSLRuntimeMonitorTest {
    @Test
    fun `memory snapshot reports safe JVM and best effort host metrics`() {
        val snapshot = KSLRuntimeMonitor.memorySnapshot()

        assertTrue(snapshot.heapUsedBytes >= 0L)
        assertTrue(snapshot.heapCommittedBytes >= 0L)
        assertTrue(snapshot.heapMaxBytes == -1L || snapshot.heapMaxBytes >= 0L)
        assertTrue(snapshot.nonHeapUsedBytes >= 0L)
        assertTrue(snapshot.physicalMemoryBytes == -1L || snapshot.physicalMemoryBytes > 0L)
        assertTrue(snapshot.freePhysicalMemoryBytes == -1L || snapshot.freePhysicalMemoryBytes >= 0L)
    }

    @Test
    fun `runtime snapshot exposes bounded CPU measurements when supported`() {
        val snapshot = KSLRuntimeMonitor.snapshot()

        assertTrue(snapshot.processors >= 1)
        assertTrue(snapshot.liveThreads >= 0)
        assertTrue(snapshot.daemonThreads >= 0)
        assertTrue(snapshot.gcCount >= 0L)
        assertTrue(snapshot.gcTimeMillis >= 0L)
        assertTrue(snapshot.processCpuLoad == null || snapshot.processCpuLoad in 0.0..1.0)
        assertTrue(snapshot.systemCpuLoad == null || snapshot.systemCpuLoad in 0.0..1.0)
    }
}
