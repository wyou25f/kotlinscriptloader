package ru.privateserver.ksl.std.collections

/** Returns a stable snapshot grouped by [keySelector], preserving encounter order. */
fun <T, K> Iterable<T>.kslGroupBySnapshot(keySelector: (T) -> K): Map<K, List<T>> {
    val result = LinkedHashMap<K, MutableList<T>>()
    for (element in this) result.getOrPut(keySelector(element)) { ArrayList() }.add(element)
    return result.mapValuesTo(LinkedHashMap()) { (_, values) -> values.toList() }
}

/** Splits this iterable into immutable snapshots of at most [size] elements. */
fun <T> Iterable<T>.kslChunked(size: Int): List<List<T>> {
    require(size in 1..100_000) { "size must be in 1..100000" }
    val result = ArrayList<List<T>>()
    var chunk = ArrayList<T>(size)
    for (element in this) {
        chunk.add(element)
        if (chunk.size == size) {
            result.add(chunk.toList())
            chunk = ArrayList(size)
        }
    }
    if (chunk.isNotEmpty()) result.add(chunk.toList())
    return result.toList()
}

/** Returns immutable accepted and rejected snapshots without modifying the source. */
fun <T> Iterable<T>.kslPartition(predicate: (T) -> Boolean): Pair<List<T>, List<T>> {
    val accepted = ArrayList<T>()
    val rejected = ArrayList<T>()
    for (element in this) if (predicate(element)) accepted.add(element) else rejected.add(element)
    return accepted.toList() to rejected.toList()
}
