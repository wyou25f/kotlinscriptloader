package ru.privateserver.ksl.rt

import java.lang.management.ManagementFactory

data class KSLRuntimeSnapshot(
    val heapUsedBytes: Long,
    val heapCommittedBytes: Long,
    val heapMaxBytes: Long,
    val nonHeapUsedBytes: Long,
    val processors: Int,
    val processCpuLoad: Double?,
    val systemCpuLoad: Double?,
    val systemLoadAverage: Double,
    val liveThreads: Int,
    val daemonThreads: Int,
    val gcCount: Long,
    val gcTimeMillis: Long
) {
    val heapUsedPercent: Double?
        get() = if (heapMaxBytes > 0L) heapUsedBytes * 100.0 / heapMaxBytes else null
}

/** Read-only JVM/host telemetry compatible with Java 8. */
object KSLRuntimeMonitor {
    @JvmStatic
    fun snapshot(): KSLRuntimeSnapshot {
        val memory = ManagementFactory.getMemoryMXBean()
        val heap = memory.heapMemoryUsage
        val nonHeap = memory.nonHeapMemoryUsage
        val threads = ManagementFactory.getThreadMXBean()
        val gcBeans = ManagementFactory.getGarbageCollectorMXBeans()
        val os = ManagementFactory.getOperatingSystemMXBean()

        return KSLRuntimeSnapshot(
            heapUsedBytes = heap.used.toLong().coerceAtLeast(0L),
            heapCommittedBytes = heap.committed.toLong().coerceAtLeast(0L),
            heapMaxBytes = heap.max.toLong(),
            nonHeapUsedBytes = nonHeap.used.toLong().coerceAtLeast(0L),
            processors = os.availableProcessors().coerceAtLeast(1),
            processCpuLoad = readCpuMetric(os, "getProcessCpuLoad"),
            systemCpuLoad = readCpuMetric(os, "getSystemCpuLoad"),
            systemLoadAverage = os.systemLoadAverage,
            liveThreads = threads.threadCount,
            daemonThreads = threads.daemonThreadCount,
            gcCount = gcBeans.fold(0L) { total, bean ->
                total + bean.collectionCount.toLong().coerceAtLeast(0L)
            },
            gcTimeMillis = gcBeans.fold(0L) { total, bean ->
                total + bean.collectionTime.toLong().coerceAtLeast(0L)
            }
        )
    }

    private fun readCpuMetric(bean: Any, methodName: String): Double? = runCatching {
        val value = bean.javaClass.getMethod(methodName).invoke(bean) as? Number
        value?.toDouble()?.takeIf { it >= 0.0 && !it.isNaN() && !it.isInfinite() }
    }.getOrNull()
}
