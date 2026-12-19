package ru.privateserver.ksl.std.cache

import java.util.LinkedHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/** A bounded, thread-safe LRU cache with optional time-to-live expiration. */
class KSLCache<K : Any, V : Any> @JvmOverloads constructor(
    private val maxEntries: Int = 1024,
    ttl: Long = 0,
    ttlUnit: TimeUnit = TimeUnit.MILLISECONDS
) {
    private data class Entry<V>(val value: V, val expiresAtNanos: Long)
    private val ttlNanos: Long
    private val entries = object : LinkedHashMap<K, Entry<V>>(16, 0.75f, true) {}
    private val hitCounter = AtomicLong()
    private val missCounter = AtomicLong()
    private val evictionCounter = AtomicLong()

    init {
        require(maxEntries in 1..1_000_000) { "maxEntries must be in 1..1000000" }
        require(ttl >= 0) { "ttl cannot be negative" }
        ttlNanos = if (ttl == 0L) 0L else ttlUnit.toNanos(ttl).also {
            require(it > 0) { "ttl is too small or overflows nanosecond precision" }
        }
    }

    @Synchronized
    fun get(key: K): V? {
        val entry = entries[key] ?: run { missCounter.incrementAndGet(); return null }
        if (isExpired(entry)) {
            entries.remove(key)
            missCounter.incrementAndGet()
            return null
        }
        hitCounter.incrementAndGet()
        return entry.value
    }

    @Synchronized
    fun put(key: K, value: V): V? {
        val previous = entries.put(key, Entry(value, expirationFromNow()))
        evictExpired()
        while (entries.size > maxEntries) {
            val eldest = entries.entries.iterator()
            if (!eldest.hasNext()) break
            eldest.next()
            eldest.remove()
            evictionCounter.incrementAndGet()
        }
        return previous?.takeUnless { isExpired(it) }?.value
    }

    @Synchronized
    fun remove(key: K): V? = entries.remove(key)?.takeUnless { isExpired(it) }?.value

    @Synchronized
    fun clear() = entries.clear()

    @Synchronized
    fun size(): Int { evictExpired(); return entries.size }

    fun stats(): Stats = Stats(hitCounter.get(), missCounter.get(), evictionCounter.get(), size())

    data class Stats(val hits: Long, val misses: Long, val evictions: Long, val size: Int) {
        val hitRate: Double get() = if (hits + misses == 0L) 0.0 else hits.toDouble() / (hits + misses)
    }

    private fun expirationFromNow(): Long = if (ttlNanos == 0L) 0L else System.nanoTime() + ttlNanos
    private fun isExpired(entry: Entry<V>): Boolean = entry.expiresAtNanos != 0L && System.nanoTime() - entry.expiresAtNanos >= 0L
    private fun evictExpired() {
        val iterator = entries.values.iterator()
        while (iterator.hasNext()) if (isExpired(iterator.next())) iterator.remove()
    }
}
