package ru.privateserver.ksl.std.collections

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class KSLCollectionsTest {
    @Test fun groupingPreservesOrderAndReturnsSnapshots() {
        val source = mutableListOf("a1", "b1", "a2")
        val grouped = source.kslGroupBySnapshot { it.first() }
        source.add("a3")
        assertEquals(listOf("a1", "a2"), grouped['a'])
        assertEquals(listOf("b1"), grouped['b'])
    }

    @Test fun chunkingHandlesBoundariesAndRejectsInvalidSizes() {
        assertEquals(listOf(listOf(1, 2), listOf(3, 4), listOf(5)), (1..5).kslChunked(2))
        assertEquals(emptyList<List<Int>>(), emptyList<Int>().kslChunked(3))
        assertThrows(IllegalArgumentException::class.java) { listOf(1).kslChunked(0) }
        assertThrows(IllegalArgumentException::class.java) { listOf(1).kslChunked(100_001) }
    }

    @Test fun partitionDoesNotMutateSource() {
        val source = listOf(1, 2, 3, 4)
        val (even, odd) = source.kslPartition { it % 2 == 0 }
        assertEquals(listOf(2, 4), even)
        assertEquals(listOf(1, 3), odd)
        assertEquals(listOf(1, 2, 3, 4), source)
    }
}
