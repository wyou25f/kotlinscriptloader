package ru.privateserver.ksl.std.cache

import java.util.LinkedHashMap
import java.util.PriorityQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * A bounded, thread-safe LRU cache with optional time-to-live expiration.
 *
 * Expiration is maintained in insertion order because every entry uses the same TTL.
 * This avoids scanning the full LRU map on every write while preserving monotonic-time checks.
 */
class KSLCache<K : Any, V : Any> @JvmOverloads constructor(
    private val maxEntries: Int = 1024,
    ttl: Long = 0,
    ttlUnit: TimeUnit = TimeUnit.MILLISECONDS
) {
    private data class Entry<V>(val value: V, val expiresAtNanos: Long, val generation: Long)
    private data class Expiry<K>(val key: K, val generation: Long)

    private val ttlNanos: Long
    private val entries = object : LinkedHashMap<K, Entry<V>>(16, 0.75f, true) {}
    private val expirations = PriorityQueue<Expiry<K>>(compareBy { it.generation })
    private val generations = HashMap<K, Long>()
    private var generation = 0L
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
        purgeExpired()
        val entry = entries[key] ?: run {
            missCounter.incrementAndGet()
            return null
        }
        hitCounter.incrementAndGet()
        return entry.value
    }

    @Synchronized
    fun put(key: K, value: V): V? {
        purgeExpired()
        val previous = entries[key]
        val nextGeneration = ++generation
        val entry = Entry(value, expirationFromNow(), nextGeneration)
        entries[key] = entry
        generations[key] = nextGeneration
        if (ttlNanos > 0L) {
            expirations.add(Expiry(key, nextGeneration))
            compactExpiryQueueIfNeeded()
        }
        while (entries.size > maxEntries) {
            val eldest = entries.entries.iterator()
            if (!eldest.hasNext()) break
            val removed = eldest.next()
            eldest.remove()
            generations.remove(removed.key)
            evictionCounter.incrementAndGet()
        }
        return previous?.value
    }

    @Synchronized
    fun remove(key: K): V? {
        purgeExpired()
        generations.remove(key)
        return entries.remove(key)?.value
    }

    @Synchronized
    fun clear() {
        entries.clear()
        expirations.clear()
        generations.clear()
    }

    @Synchronized
    fun size(): Int {
        purgeExpired()
        return entries.size
    }

    fun stats(): Stats = Stats(hitCounter.get(), missCounter.get(), evictionCounter.get(), size())

    data class Stats(val hits: Long, val misses: Long, val evictions: Long, val size: Int) {
        val hitRate: Double get() = if (hits + misses == 0L) 0.0 else hits.toDouble() / (hits + misses)
    }

    private fun expirationFromNow(): Long =
        if (ttlNanos == 0L) 0L else System.nanoTime() + ttlNanos

    private fun isExpired(entry: Entry<V>): Boolean =
        entry.expiresAtNanos != 0L && System.nanoTime() - entry.expiresAtNanos >= 0L

    private fun purgeExpired() {
        if (ttlNanos == 0L) return
        while (true) {
            val next = expirations.peek() ?: return
            val currentGeneration = generations[next.key]
            if (currentGeneration == null || currentGeneration != next.generation) {
                expirations.poll()
                continue
            }
            val current = entries[next.key] ?: run {
                expirations.poll()
                generations.remove(next.key)
                continue
            }
            if (!isExpired(current)) return
            expirations.poll()
            entries.remove(next.key)
            generations.remove(next.key)
        }
    }

    // Repeatedly replacing one hot key must not let stale expiry records grow without bound.
    private fun compactExpiryQueueIfNeeded() {
        if (expirations.size <= maxOf(64, entries.size * 4)) return
        expirations.clear()
        entries.forEach { (key, entry) ->
            if (entry.expiresAtNanos != 0L) expirations.add(Expiry(key, entry.generation))
        }
    }
}
