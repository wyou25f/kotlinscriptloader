package ru.privateserver.ksl.std.cache

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class KSLCacheTest {
    @Test fun evictsLeastRecentlyUsedEntryAtCapacity() {
        val cache = KSLCache<String, Int>(2)
        cache.put("a", 1); cache.put("b", 2)
        assertEquals(1, cache.get("a"))
        cache.put("c", 3)
        assertNull(cache.get("b"))
        assertEquals(1, cache.get("a"))
        assertEquals(3, cache.get("c"))
        assertEquals(1, cache.stats().evictions)
    }

    @Test fun expiresEntriesUsingMonotonicTime() {
        val cache = KSLCache<String, String>(4, 10, TimeUnit.MILLISECONDS)
        cache.put("key", "value")
        Thread.sleep(30)
        assertNull(cache.get("key"))
        assertEquals(0, cache.size())
    }

    @Test fun replacingAnEntryResetsItsExpirationDeadline() {
        val cache = KSLCache<String, String>(4, 500, TimeUnit.MILLISECONDS)
        cache.put("key", "old")
        Thread.sleep(300)
        cache.put("key", "new")
        Thread.sleep(300)
        assertEquals("new", cache.get("key"))
        Thread.sleep(300)
        assertNull(cache.get("key"))
    }

    @Test fun staleExpiryRecordsDoNotDeleteReplacementValues() {
        val cache = KSLCache<String, Int>(2, 500, TimeUnit.MILLISECONDS)
        cache.put("hot", 1)
        repeat(20) { cache.put("hot", it + 2) }
        Thread.sleep(250)
        assertEquals(21, cache.get("hot"))
        Thread.sleep(300)
        assertNull(cache.get("hot"))
    }

    @Test fun expiredEntriesAreRemovedWithoutChangingLruOrderOfLiveEntries() {
        val cache = KSLCache<String, Int>(2, 600, TimeUnit.MILLISECONDS)
        cache.put("expires", 1)
        Thread.sleep(350)
        cache.put("live", 2)
        Thread.sleep(350)
        assertEquals(2, cache.get("live"))
        cache.put("new", 3)
        assertNull(cache.get("expires"))
        assertEquals(2, cache.get("live"))
        assertEquals(3, cache.get("new"))
    }

    @Test fun tracksHitsAndMisses() {
        val cache = KSLCache<String, Int>()
        cache.put("x", 1)
        assertEquals(1, cache.get("x"))
        assertNull(cache.get("missing"))
        assertEquals(1L, cache.stats().hits)
        assertEquals(1L, cache.stats().misses)
        assertEquals(0.5, cache.stats().hitRate)
    }

    @Test fun supportsConcurrentAccess() {
        val cache = KSLCache<Int, Int>(128)
        val workers = (0 until 8).map { worker -> thread { repeat(1000) { cache.put(worker * 1000 + it, it); cache.get(worker * 1000 + it) } } }
        workers.forEach { it.join() }
        assertTrue(cache.size() <= 128)
    }

    @Test fun validatesCapacityAndTtl() {
        assertThrows(IllegalArgumentException::class.java) { KSLCache<String, String>(0) }
        assertThrows(IllegalArgumentException::class.java) { KSLCache<String, String>(ttl = -1) }
    }
}
