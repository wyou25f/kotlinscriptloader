package ru.privateserver.ksl.entity

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import ru.privateserver.ksl.rt.KSLRuntimeScope
import java.util.concurrent.atomic.AtomicInteger

class KSLScopedRegistrationTest {

    @Test
    fun `completed resource detaches cleanup from its runtime scope`() {
        val scope = KSLRuntimeScope("entity-hooks")
        val calls = AtomicInteger()
        val registration = KSLScopedRegistration.bind(scope) { calls.incrementAndGet() }

        assertEquals(1, scope.ownedResourceCount)

        registration.close()
        registration.close()

        assertEquals(0, scope.ownedResourceCount)
        scope.close()
        assertEquals(0, calls.get())
    }

    @Test
    fun `active resource cleanup still runs when its scope closes`() {
        val scope = KSLRuntimeScope("entity-hooks")
        val calls = AtomicInteger()
        KSLScopedRegistration.bind(scope) { calls.incrementAndGet() }

        scope.close()

        assertEquals(1, calls.get())
        assertTrue(scope.isClosed)
        assertEquals(0, scope.ownedResourceCount)
    }

    @Test
    fun `binding to a closed scope cleans up and rejects the registration`() {
        val scope = KSLRuntimeScope("closed-entity-hooks")
        scope.close()
        val calls = AtomicInteger()

        val failure = runCatching {
            KSLScopedRegistration.bind(scope) { calls.incrementAndGet() }
        }.exceptionOrNull()

        assertTrue(failure is IllegalStateException)
        assertEquals(1, calls.get())
        assertFalse(scope.isClosed.not())
    }
}
