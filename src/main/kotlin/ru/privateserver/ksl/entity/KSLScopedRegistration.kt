package ru.privateserver.ksl.entity

import ru.privateserver.ksl.rt.KSLRuntimeScope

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
            return try {
                KSLScopedRegistration(scope.onClose(cleanup))
            } catch (error: IllegalStateException) {
                // KSLRuntimeScope runs the callback immediately when already closed.
                // Keep this fallback idempotent for any alternate scope implementation.
                cleanup()
                throw error
            }
        }
    }
}
