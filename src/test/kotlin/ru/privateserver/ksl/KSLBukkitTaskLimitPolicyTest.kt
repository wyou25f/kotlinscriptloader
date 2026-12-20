package ru.privateserver.ksl

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class KSLBukkitTaskLimitPolicyTest {
    @Test
    fun `admits tasks while both per script and global capacity remain`() {
        assertTrue(canTrackBukkitTask(4, 99, 10, 100))
    }

    @Test
    fun `rejects a script that reaches its own task limit`() {
        assertFalse(canTrackBukkitTask(10, 10, 10, 100))
    }

    @Test
    fun `rejects aggregate task growth after the global limit is reached`() {
        assertFalse(canTrackBukkitTask(2, 100, 10, 100))
    }

    @Test
    fun `validates task counts and configured limits`() {
        assertThrows(IllegalArgumentException::class.java) {
            canTrackBukkitTask(-1, 0, 10, 100)
        }
        assertThrows(IllegalArgumentException::class.java) {
            canTrackBukkitTask(0, -1, 10, 100)
        }
        assertThrows(IllegalArgumentException::class.java) {
            canTrackBukkitTask(0, 0, 0, 100)
        }
        assertThrows(IllegalArgumentException::class.java) {
            canTrackBukkitTask(0, 0, 10, 0)
        }
    }
}
