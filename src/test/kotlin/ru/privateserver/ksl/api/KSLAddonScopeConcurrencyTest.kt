package ru.privateserver.ksl.api

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.bukkit.plugin.Plugin
import java.lang.reflect.Proxy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class KSLAddonScopeConcurrencyTest {
    private fun scope(): KSLAddonScope {
        val plugin = Proxy.newProxyInstance(
            Plugin::class.java.classLoader,
            arrayOf(Plugin::class.java)
        ) { _, _, _ -> null } as Plugin
        return KSLAddonScope(plugin, subscribeAction = { _, _ -> AutoCloseable { } })
    }

    @Test
    fun childScopeClosesWithParentInReverseRegistrationOrder() {
        val parent = scope()
        val child = parent.childScope()
        val closed = mutableListOf<String>()
        child.own(AutoCloseable { closed += "child" })
        parent.own(AutoCloseable { closed += "parent" })

        parent.close()

        assertEquals(listOf("parent", "child"), closed)
        assertTrue(child.isClosed)
        assertEquals(0, child.resourceCount)
    }

    @Test
    fun concurrentCloseWaitsForCleanupCompletion() {
        val scope = scope()
        val cleanupStarted = CountDownLatch(1)
        val allowCleanupToFinish = CountDownLatch(1)
        val secondCloseReturned = CountDownLatch(1)

        scope.own(AutoCloseable {
            cleanupStarted.countDown()
            allowCleanupToFinish.await()
        })

        val firstCloser = Thread { scope.close() }
        val secondCloser = Thread {
            scope.close()
            secondCloseReturned.countDown()
        }

        firstCloser.start()
        try {
            assertTrue(cleanupStarted.await(2, TimeUnit.SECONDS))
            secondCloser.start()
            assertFalse(secondCloseReturned.await(100, TimeUnit.MILLISECONDS))
        } finally {
            allowCleanupToFinish.countDown()
        }

        firstCloser.join(2_000)
        secondCloser.join(2_000)
        assertFalse(firstCloser.isAlive)
        assertFalse(secondCloser.isAlive)
        assertTrue(secondCloseReturned.count == 0L)
    }

    @Test
    fun reentrantCloseFromCleanupDoesNotDeadlock() {
        val scope = scope()
        var laterResourceClosed = false
        scope.own(AutoCloseable { scope.close() })
        scope.own(AutoCloseable { laterResourceClosed = true })

        scope.close()

        assertTrue(laterResourceClosed)
        assertTrue(scope.isClosed)
    }
}
