package ru.privateserver.ksl

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class KSLBukkitListenerLimitPolicyTest {
    @Test
    fun `admits listeners while per script and global capacity remain`() {
        assertTrue(canTrackBukkitListener(4, 99, 10, 100))
    }

    @Test
    fun `rejects registrations at the per script limit`() {
        assertFalse(canTrackBukkitListener(10, 10, 10, 100))
    }

    @Test
    fun `rejects registrations at the aggregate server limit`() {
        assertFalse(canTrackBukkitListener(2, 100, 10, 100))
    }

    @Test
    fun `validates listener counts and limits`() {
        assertThrows(IllegalArgumentException::class.java) {
            canTrackBukkitListener(-1, 0, 10, 100)
        }
        assertThrows(IllegalArgumentException::class.java) {
            canTrackBukkitListener(0, -1, 10, 100)
        }
        assertThrows(IllegalArgumentException::class.java) {
            canTrackBukkitListener(0, 0, 0, 100)
        }
        assertThrows(IllegalArgumentException::class.java) {
            canTrackBukkitListener(0, 0, 10, 0)
        }
    }
}
