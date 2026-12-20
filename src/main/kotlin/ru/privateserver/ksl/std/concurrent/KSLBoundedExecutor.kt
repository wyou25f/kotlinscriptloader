package ru.privateserver.ksl.std.concurrent

import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CompletableFuture
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * A bounded worker pool for script-side blocking I/O and CPU work.
 *
 * Do not access Bukkit/Paper world, entity, player or inventory APIs from these workers.
 * Queue saturation is reported instead of allowing unbounded memory growth.
 */
class KSLBoundedExecutor @JvmOverloads constructor(
    threads: Int = Runtime.getRuntime().availableProcessors().coerceIn(1, 8),
    queueCapacity: Int = 256,
    threadName: String = "KSL-STD"
) : AutoCloseable {

    private val executor: ThreadPoolExecutor

    init {
        require(threads in 1..64) { "threads must be in 1..64" }
        require(queueCapacity in 1..100_000) { "queueCapacity must be in 1..100000" }
        require(threadName.isNotBlank() && threadName.length <= 64) {
            "threadName must contain 1..64 characters"
        }
        val sequence = AtomicInteger()
        val factory = ThreadFactory { task ->
            Thread(task, "$threadName-${sequence.incrementAndGet()}").apply {
                isDaemon = true
            }
        }
        executor = ThreadPoolExecutor(
            threads,
            threads,
            0L,
            TimeUnit.MILLISECONDS,
            ArrayBlockingQueue(queueCapacity),
            factory,
            ThreadPoolExecutor.AbortPolicy()
        )
    }

    /** Submits work without blocking the caller; saturation completes the future exceptionally. */
    fun <T> submit(task: () -> T): CompletableFuture<T> {
        val result = CompletableFuture<T>()
        try {
            executor.execute {
                if (result.isCancelled) return@execute
                try {
                    result.complete(task())
                } catch (failure: Throwable) {
                    if (failure is VirtualMachineError || failure is ThreadDeath || failure is LinkageError) {
                        result.completeExceptionally(failure)
                        throw failure
                    }
                    result.completeExceptionally(failure)
                }
            }
        } catch (rejected: RejectedExecutionException) {
            result.completeExceptionally(rejected)
        }
        return result
    }

    /** Enqueues a fire-and-forget task, returning false when the bounded queue is full or closed. */
    fun execute(task: Runnable): Boolean = try {
        executor.execute(task)
        true
    } catch (_: RejectedExecutionException) {
        false
    }

    val queuedTasks: Int
        get() = executor.queue.size

    val activeThreads: Int
        get() = executor.activeCount

    val isShutdown: Boolean
        get() = executor.isShutdown

    /** Gracefully stops workers, then interrupts remaining tasks after the timeout. */
    @JvmOverloads
    fun shutdown(timeout: Long = 3, unit: TimeUnit = TimeUnit.SECONDS): Boolean {
        require(timeout >= 0) { "timeout cannot be negative" }
        executor.shutdown()
        if (executor.awaitTermination(timeout, unit)) return true
        executor.shutdownNow()
        return executor.awaitTermination(1, TimeUnit.SECONDS)
    }

    /** Non-blocking close; use [shutdown] when the caller can wait for termination. */
    override fun close() {
        executor.shutdown()
    }
}
