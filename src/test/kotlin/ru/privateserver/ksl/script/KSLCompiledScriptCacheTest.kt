package ru.privateserver.ksl.script

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class KSLCompiledScriptCacheTest {
    @Test
    fun hitsAndMissesAreCounted() {
        val cache = KSLCompiledScriptCache<String>(2)
        val key = KSLCompileCacheKey("one", "source-a")
        assertNull(cache.get(key))
        cache.put(key, "compiled")
        assertEquals("compiled", cache.get(key))
        val stats = cache.stats()
        assertEquals(1L, stats.hits)
        assertEquals(1L, stats.misses)
        assertEquals(0.5, stats.hitRate)
    }

    @Test
    fun newerFingerprintReplacesOldEntryForSameScript() {
        val cache = KSLCompiledScriptCache<String>(3)
        cache.put(KSLCompileCacheKey("one", "old"), "old")
        cache.put(KSLCompileCacheKey("one", "new"), "new")
        assertNull(cache.get(KSLCompileCacheKey("one", "old")))
        assertEquals("new", cache.get(KSLCompileCacheKey("one", "new")))
        assertEquals(1, cache.stats().size)
    }

    @Test
    fun leastRecentlyUsedEntryIsEvicted() {
        val cache = KSLCompiledScriptCache<String>(2)
        val first = KSLCompileCacheKey("one", "a")
        val second = KSLCompileCacheKey("two", "b")
        val third = KSLCompileCacheKey("three", "c")
        cache.put(first, "1")
        cache.put(second, "2")
        cache.get(first)
        cache.put(third, "3")
        assertEquals("1", cache.get(first))
        assertNull(cache.get(second))
        assertEquals(1L, cache.stats().evictions)
    }

    @Test
    fun evictionRemovesTheScriptReverseIndex() {
        val cache = KSLCompiledScriptCache<String>(1)
        cache.put(KSLCompileCacheKey("one", "a"), "1")
        cache.put(KSLCompileCacheKey("two", "b"), "2")

        assertEquals(0, cache.invalidateScript("one"), "evicted scripts must not leave stale reverse-index entries")
        assertEquals(1, cache.invalidateScript("two"))
        assertEquals(0, cache.stats().size)
    }

    @Test
    fun resizingShrinksLruEntriesAndKeepsReverseIndexConsistent() {
        val cache = KSLCompiledScriptCache<String>(4)
        val keys = (1..4).map { KSLCompileCacheKey("script-$it", "fingerprint-$it") }
        keys.forEachIndexed { index, key -> cache.put(key, "value-$index") }

        assertEquals(2, cache.resize(2))
        assertEquals(2, cache.stats().size)
        assertEquals(2, cache.stats().maxSize)
        assertEquals(2, cache.stats().evictions)
        assertEquals(0, cache.invalidateScript("script-1"))
        assertEquals(0, cache.invalidateScript("script-2"))
        assertEquals(1, cache.invalidateScript("script-3"))
        assertEquals(1, cache.invalidateScript("script-4"))

        cache.resize(3)
        assertEquals(3, cache.stats().maxSize)
        assertEquals(0, cache.stats().size)
    }

    @Test
    fun `fifty script workload remains within the reduced cache budget`() {
        val cache = KSLCompiledScriptCache<String>(64)
        val keys = (1..50).map { KSLCompileCacheKey("script-$it", "fingerprint-$it") }
        keys.forEachIndexed { index, key -> cache.put(key, "compiled-$index") }

        assertEquals(50, cache.stats().size)
        assertEquals(34, cache.resize(16))
        assertEquals(16, cache.stats().size)
        assertEquals(16, cache.stats().maxSize)

        keys.take(34).forEach { assertEquals(0, cache.invalidateScript(it.scriptId)) }
        keys.drop(34).forEach { assertEquals(1, cache.invalidateScript(it.scriptId)) }
        assertEquals(0, cache.stats().size)
    }

    @Test
    fun invalidationAndClearReturnRemovedCounts() {
        val cache = KSLCompiledScriptCache<String>(3)
        cache.put(KSLCompileCacheKey("one", "a"), "1")
        cache.put(KSLCompileCacheKey("two", "b"), "2")
        assertEquals(1, cache.invalidateScript("one"))
        assertEquals(1, cache.clear())
        assertEquals(0, cache.stats().size)
    }
    @Test
    fun `older in-flight compile cannot overwrite newer request eligibility`() {
        val tracker = KSLCompileRequestTracker()
        val older = tracker.begin("same-script")
        val newer = tracker.begin("same-script")

        assertFalse(tracker.isLatest("same-script", older))
        assertTrue(tracker.isLatest("same-script", newer))

        tracker.finish("same-script", older)
        assertTrue(tracker.isLatest("same-script", newer), "finishing an older request must not clear the newer token")

        tracker.finish("same-script", newer)
        assertFalse(tracker.isLatest("same-script", newer))
    }

    @Test
    fun `finishing latest request releases per-script tracking state`() {
        val tracker = KSLCompileRequestTracker()
        val request = tracker.begin("temporary-script")

        assertTrue(tracker.isLatest("temporary-script", request))
        tracker.finish("temporary-script", request)
        assertFalse(tracker.isLatest("temporary-script", request))
    }

    @Test
    fun `stale request cannot execute a cache mutation`() {
        val tracker = KSLCompileRequestTracker()
        val older = tracker.begin("script")
        tracker.begin("script")
        var mutations = 0

        assertFalse(tracker.runIfLatest("script", older) { mutations++ })
        assertEquals(0, mutations)
    }

    @Test
    fun `latest request mutation is serialized and accepted`() {
        val tracker = KSLCompileRequestTracker()
        val request = tracker.begin("script")
        var mutations = 0

        assertTrue(tracker.runIfLatest("script", request) { mutations++ })
        assertEquals(1, mutations)
    }

}
