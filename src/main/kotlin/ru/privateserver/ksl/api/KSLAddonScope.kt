package ru.privateserver.ksl.api

import org.bukkit.Bukkit
import org.bukkit.event.Event
import org.bukkit.event.EventPriority
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.plugin.EventExecutor
import org.bukkit.plugin.Plugin
import org.bukkit.scheduler.BukkitTask
import ru.privateserver.ksl.KSLError
import ru.privateserver.ksl.KotlinScriptLoaderPlugin
import ru.privateserver.ksl.automation.KSLAutomationActionRegistry
import ru.privateserver.ksl.automation.KSLAutomationEngine
import ru.privateserver.ksl.kslshu.KSLTaskContext
import ru.privateserver.ksl.kslshu.KSLTaskHandle
import ru.privateserver.ksl.kslshu.KSLTaskRepeatMode
import ru.privateserver.ksl.kslshu.KSLTaskScope
import ru.privateserver.ksl.rt.KSLWorkPriority
import java.time.Duration
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Explicit owner for resources created by a KSL addon.
 *
 * Create one in [KSLAddon.onLoad] and close it in [KSLAddon.onUnload].
 * Resources are released in reverse registration order. This scope does not
 * provide JVM/process isolation and does not make Bukkit APIs thread-safe.
 */
class KSLAddonScope internal constructor(
    private val owner: Plugin,
    private val subscribeAction: (String, (Any?) -> Unit) -> AutoCloseable,
    private val taskScope: KSLTaskScope? = null
) : AutoCloseable {

    private val lock = Any()
    private val resources = mutableListOf<AutoCloseable>()
    private var closed = false
    private var closingThread: Thread? = null
    private val closeFinished = CountDownLatch(1)

    /** True after [close] has started. */
    val isClosed: Boolean
        get() = synchronized(lock) { closed }

    /** Number of resources still owned by this scope. */
    val resourceCount: Int
        get() = synchronized(lock) { resources.size }

    /**
     * Creates a child scope whose resources are released before this scope finishes closing.
     * The child shares the addon's scheduler and event-bus ownership boundary.
     */
    fun child(): KSLAddonScope = own(KSLAddonScope(owner, subscribeAction, taskScope))

    /**
     * Adds an external resource to this scope.
     *
     * If the scope is already closed, the resource is closed immediately and
     * an [IllegalStateException] is thrown.
     */
    fun <T : AutoCloseable> own(resource: T): T {
        val accepted = synchronized(lock) {
            if (closed) {
                false
            } else {
                resources.add(resource)
                true
            }
        }
        if (!accepted) {
            runCatching { resource.close() }
            throw IllegalStateException("KSL addon scope is already closed")
        }
        return resource
    }

    /** Removes and closes one previously owned resource. */
    fun release(resource: AutoCloseable): Boolean {
        val removed = synchronized(lock) {
            val index = resources.indexOfLast { it === resource }
            if (index < 0) null else resources.removeAt(index)
        } ?: return false
        removed.close()
        return true
    }

    /**
     * Schedules delayed work on the official KSL worker engine.
     * The returned handle is owned by this scope and cancelled when it closes.
     */
    fun schedule(
        delay: Duration = Duration.ZERO,
        priority: KSLWorkPriority = KSLWorkPriority.NORMAL,
        action: (KSLTaskContext) -> Unit
    ): KSLTaskHandle {
        val scheduler = taskScope ?: error("KSL scheduler is unavailable for this addon scope")
        return ownTask(scheduler.schedule(delay, priority, action))
    }

    /** Schedules a full task specification; the addon owner is always enforced by this scope. */
    fun schedule(spec: KSLTaskSpec): KSLTaskHandle {
        val scheduler = taskScope ?: error("KSL scheduler is unavailable for this addon scope")
        return ownTask(scheduler.schedule(spec))
    }


    /** Schedules recurring work; FIXED_DELAY waits after completion, FIXED_RATE follows the target cadence. */
    fun repeat(
        interval: Duration,
        initialDelay: Duration = Duration.ZERO,
        mode: KSLTaskRepeatMode = KSLTaskRepeatMode.FIXED_DELAY,
        priority: KSLWorkPriority = KSLWorkPriority.NORMAL,
        action: (KSLTaskContext) -> Unit
    ): KSLTaskHandle {
        val scheduler = taskScope ?: error("KSL scheduler is unavailable for this addon scope")
        return ownTask(scheduler.repeat(interval, initialDelay, mode, priority, action))
    }

    /** Creates an automation engine and binds it to this addon's resource lifecycle. */
    fun automation(actions: KSLAutomationActionRegistry): KSLAutomationEngine =
        own(KSLAutomationEngine(this, actions))

    /** Adopts an existing task handle and cancels it when this scope closes. */
    fun ownTask(handle: KSLTaskHandle): KSLTaskHandle {
        val resource = AutoCloseable { handle.cancel(true) }
        own(resource)

        // Publish completion only after the scope has released the task resource.
        // This makes awaiting the returned handle a synchronization point for cleanup.
        val completion = CompletableFuture<ru.privateserver.ksl.kslshu.KSLTaskResult>()
        handle.completion.whenComplete { result, failure ->
            try {
                release(resource)
            } catch (cleanupFailure: Throwable) {
                if (failure != null) {
                    failure.addSuppressed(cleanupFailure)
                } else {
                    completion.completeExceptionally(cleanupFailure)
                    return@whenComplete
                }
            }

            if (failure != null) completion.completeExceptionally(failure)
            else completion.complete(result)
        }
        return KSLTaskHandle(handle.id, handle.owner, completion) { interrupt ->
            handle.cancel(interrupt)
        }
    }

    /** Subscribes to a KSL event-bus topic and owns the returned subscription. */
    fun subscribe(topic: String, handler: (Any?) -> Unit): AutoCloseable =
        own(subscribeAction(topic, handler))

    /**
     * Registers a Bukkit listener and automatically unregisters it on [close].
     * Registration must happen on the server thread.
     */
    fun <T : Listener> registerEvents(listener: T): T {
        Bukkit.getPluginManager().registerEvents(listener, owner)
        own(AutoCloseable { HandlerList.unregisterAll(listener) })
        return listener
    }

    /**
     * Registers one typed Bukkit event handler.
     * Registration must happen on the server thread.
     */
    fun <T : Event> listen(
        eventType: Class<T>,
        priority: EventPriority = EventPriority.NORMAL,
        ignoreCancelled: Boolean = false,
        handler: (T) -> Unit
    ): AutoCloseable {
        val listener = object : Listener {}
        val executor = EventExecutor { _, event ->
            if (eventType.isInstance(event)) {
                try {
                    handler(eventType.cast(event))
                } catch (failure: Throwable) {
                    owner.logger.warning(
                        "[KSL] ${KSLError.ADDON_LISTENER_FAILED.tag} " +
                            "listen<${eventType.simpleName}>: ${failure::class.simpleName}: ${failure.message}"
                    )
                }
            }
        }
        Bukkit.getPluginManager().registerEvent(
            eventType,
            listener,
            priority,
            executor,
            owner,
            ignoreCancelled
        )
        return own(AutoCloseable { HandlerList.unregisterAll(listener) })
    }

    /** Reified Kotlin shortcut for [listen]. */
    inline fun <reified T : Event> listen(
        priority: EventPriority = EventPriority.NORMAL,
        ignoreCancelled: Boolean = false,
        noinline handler: (T) -> Unit
    ): AutoCloseable = listen(T::class.java, priority, ignoreCancelled, handler)

    /** Schedules one task on the server thread and cancels it when the scope closes. */
    fun runSync(block: () -> Unit): BukkitTask =
        trackOneShot({ runnable -> Bukkit.getScheduler().runTask(owner, runnable) }, block)

    /** Schedules one task asynchronously; do not access Bukkit world/entity/inventory state. */
    fun runAsync(block: () -> Unit): BukkitTask =
        trackOneShot({ runnable -> Bukkit.getScheduler().runTaskAsynchronously(owner, runnable) }, block)

    /** Schedules a server-thread task after [delayTicks]. */
    fun runSyncLater(delayTicks: Long, block: () -> Unit): BukkitTask {
        require(delayTicks >= 0L) { "delayTicks must not be negative" }
        return trackOneShot({ runnable -> Bukkit.getScheduler().runTaskLater(owner, runnable, delayTicks) }, block)
    }

    /** Schedules an async task after [delayTicks]. */
    fun runAsyncLater(delayTicks: Long, block: () -> Unit): BukkitTask {
        require(delayTicks >= 0L) { "delayTicks must not be negative" }
        return trackOneShot({ runnable -> Bukkit.getScheduler().runTaskLaterAsynchronously(owner, runnable, delayTicks) }, block)
    }

    /** Repeats a task on the server thread. [periodTicks] must be positive. */
    fun runSyncRepeating(
        initialDelayTicks: Long = 0L,
        periodTicks: Long,
        block: () -> Unit
    ): BukkitTask {
        require(initialDelayTicks >= 0L) { "initialDelayTicks must not be negative" }
        require(periodTicks > 0L) { "periodTicks must be positive" }
        return track(
            Bukkit.getScheduler().runTaskTimer(owner, Runnable(block), initialDelayTicks, periodTicks)
        )
    }

    /** Repeats a task asynchronously. Bukkit world/entity/inventory access is not safe in [block]. */
    fun runAsyncRepeating(
        initialDelayTicks: Long = 0L,
        periodTicks: Long,
        block: () -> Unit
    ): BukkitTask {
        require(initialDelayTicks >= 0L) { "initialDelayTicks must not be negative" }
        require(periodTicks > 0L) { "periodTicks must be positive" }
        return track(
            Bukkit.getScheduler().runTaskTimerAsynchronously(owner, Runnable(block), initialDelayTicks, periodTicks)
        )
    }

    /**
     * Tracks one-shot Bukkit tasks only until their callback finishes. Without
     * this release, every completed task would stay strongly referenced by a
     * long-lived addon scope until the addon itself unloads.
     *
     * The post-schedule checks cover both races: the scope may close before the
     * scheduler returns a handle, or an async callback may finish before that
     * handle has been stored.
     */
    internal fun trackOneShot(
        schedule: (Runnable) -> BukkitTask,
        block: () -> Unit
    ): BukkitTask {
        val completed = AtomicBoolean(false)
        val taskReference = AtomicReference<BukkitTask?>()
        val cleanup = AutoCloseable { if (!completed.get()) taskReference.get()?.cancel() }
        own(cleanup)

        val runnable = Runnable {
            try {
                block()
            } finally {
                completed.set(true)
                release(cleanup)
            }
        }

        val task = try {
            schedule(runnable)
        } catch (failure: Throwable) {
            runCatching { release(cleanup) }.onFailure(failure::addSuppressed)
            throw failure
        }

        taskReference.set(task)
        if (completed.get()) {
            release(cleanup)
        } else if (isClosed) {
            task.cancel()
            release(cleanup)
        }
        return ScopedBukkitTask(task) { release(cleanup) }
    }

    /**
     * A returned BukkitTask is itself a public cancellation handle. Wrap it so
     * explicit cancellation releases the scope's callback immediately instead
     * of retaining it until addon unload.
     */
    private class ScopedBukkitTask(
        private val delegate: BukkitTask,
        private val onCancel: () -> Unit
    ) : BukkitTask by delegate {
        override fun cancel() {
            // The owned cleanup performs delegate.cancel(); invoking both here
            // would cancel the same Bukkit task twice.
            onCancel()
        }
    }

    internal fun track(task: BukkitTask): BukkitTask {
        val cleanup = AutoCloseable { task.cancel() }
        own(cleanup)
        return ScopedBukkitTask(task) { release(cleanup) }
    }

    /**
     * Closes every owned resource in reverse registration order.
     * All resources are attempted even when one close operation fails.
     */
    override fun close() {
        val pending = synchronized(lock) {
            if (closed) {
                if (closingThread === Thread.currentThread()) return
                null
            } else {
                closed = true
                closingThread = Thread.currentThread()
                resources.asReversed().toList().also { resources.clear() }
            }
        }

        if (pending == null) {
            awaitCloseCompletion()
            return
        }

        var failure: Throwable? = null
        try {
            pending.forEach { resource ->
                try {
                    resource.close()
                } catch (closeFailure: Throwable) {
                    if (failure == null) {
                        failure = closeFailure
                    } else {
                        failure!!.addSuppressed(closeFailure)
                    }
                }
            }
        } finally {
            synchronized(lock) { closingThread = null }
            closeFinished.countDown()
        }
        failure?.let {
            throw IllegalStateException("One or more KSL addon resources failed to close", it)
        }
    }

    /**
     * Concurrent close callers wait until every owned resource has been attempted.
     * Reentrant close from the cleanup thread is a no-op to avoid self-deadlock.
     * Interrupted callers still wait for cleanup and have their interrupt flag restored.
     */
    private fun awaitCloseCompletion() {
        var interrupted = false
        while (true) {
            try {
                closeFinished.await()
                break
            } catch (_: InterruptedException) {
                interrupted = true
            }
        }
        if (interrupted) Thread.currentThread().interrupt()
    }

    companion object {
        /** Java-friendly factory for addon integrations. */
        @JvmStatic
        fun create(api: KSLAPI, schedulerId: String = "ksl"): KSLAddonScope {
            val plugin = api.kslPlugin
            val ksl = plugin as? KotlinScriptLoaderPlugin
                ?: throw IllegalArgumentException("KSLAddonScope requires the official KotlinScriptLoader plugin")
            val scheduler = ksl.createTaskScheduler(schedulerId)
            return createOwnedScope(api, plugin, scheduler, emptyList())
        }

        /**
         * Creates an addon scope with its own bounded KSL worker engine.
         *
         * The returned scope owns both the factory registration and the scheduler instance.
         * Prefer one isolated scope per addon, then create child scopes for internal components.
         */
        @JvmStatic
        @JvmOverloads
        fun createIsolated(
            api: KSLAPI,
            schedulerId: String,
            options: KSLTaskSchedulerOptions = KSLTaskSchedulerOptions()
        ): KSLAddonScope = create(api, schedulerId, KSLTaskSchedulerFactory.isolated(options))

        /** Registers and owns an addon-specific scheduler factory and engine instance. */
        @JvmStatic
        fun create(api: KSLAPI, schedulerId: String, factory: KSLTaskSchedulerFactory): KSLAddonScope {
            val plugin = api.kslPlugin
            val ksl = plugin as? KotlinScriptLoaderPlugin
                ?: throw IllegalArgumentException("KSLAddonScope requires the official KotlinScriptLoader plugin")
            val registration = ksl.registerSchedulerFactory(schedulerId, factory)
            try {
                val scheduler = ksl.createTaskScheduler(schedulerId)
                return createOwnedScope(api, plugin, scheduler, listOf(registration))
            } catch (failure: Throwable) {
                runCatching { registration.close() }
                throw failure
            }
        }

        private fun createOwnedScope(
            api: KSLAPI,
            plugin: Plugin,
            scheduler: KSLTaskScheduler,
            registrations: List<AutoCloseable>
        ): KSLAddonScope {
            val scope = KSLAddonScope(
                plugin,
                { topic, handler -> api.subscribe(topic, handler) },
                KSLTaskScope(scheduler, "addon:${plugin.name.lowercase()}:${UUID.randomUUID()}")
            )
            registrations.forEach(scope::own)
            scope.own(AutoCloseable { scheduler.close() })
            return scope
        }
    }
}
