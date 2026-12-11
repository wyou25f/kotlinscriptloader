package ru.privateserver.ksl.entity

import ru.privateserver.ksl.rt.KSLRuntimeScope
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Detachable link between a short-lived resource and its owning runtime scope.
 *
 * Closing the resource unregisters the scope callback immediately, so the scope
 * does not retain completed callbacks (or their script classloaders) until reload.
 */
internal class KSLScopedRegistration private constructor(
    private var handle: AutoCloseable?
) : AutoCloseable {

    @Synchronized
    override fun close() {
        val current = handle ?: return
        handle = null
        current.close()
    }

    companion object {
        fun bind(scope: KSLRuntimeScope, cleanup: () -> Unit): KSLScopedRegistration {
            val cleaned = AtomicBoolean(false)
            val action = { if (cleaned.compareAndSet(false, true)) cleanup() }
            return try {
                KSLScopedRegistration(scope.onClose(action))
            } catch (error: IllegalStateException) {
                // Also handles resource-limit rejection; the atomic guard prevents
                // duplicate cleanup when a closed scope already ran the callback.
                action()
                throw error
            }
        }
    }
}
