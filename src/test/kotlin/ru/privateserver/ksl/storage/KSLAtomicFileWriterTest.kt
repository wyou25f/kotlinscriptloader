package ru.privateserver.ksl.storage

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class KSLAtomicFileWriterTest {
    @Test
    fun writesUtf8TextAndCreatesParentDirectories() {
        val root = Files.createTempDirectory("ksl-atomic-writer").toFile()
        try {
            val target = File(root, "nested/data.txt")
            KSLAtomicFileWriter.writeText(target, "héllo\nKSL")
            assertEquals("héllo\nKSL", target.readText(Charsets.UTF_8))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun failedWriteKeepsPreviousTargetAndRemovesTemporaryFile() {
        val root = Files.createTempDirectory("ksl-atomic-writer-failure").toFile()
        try {
            val target = File(root, "state.bin")
            target.writeText("previous")
            assertThrows(IllegalStateException::class.java) {
                KSLAtomicFileWriter.writeFile(target) { temporary ->
                    temporary.writeText("partial")
                    throw IllegalStateException("simulated write failure")
                }
            }
            assertEquals("previous", target.readText())
            assertEquals(listOf("state.bin"), root.list()?.toList())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun concurrentWritersNeverExposePartialContent() {
        val root = Files.createTempDirectory("ksl-atomic-writer-concurrent").toFile()
        val pool = Executors.newFixedThreadPool(4)
        try {
            val target = File(root, "shared.txt")
            val start = CountDownLatch(1)
            val tasks = (0 until 8).map { index ->
                pool.submit {
                    start.await()
                    KSLAtomicFileWriter.writeText(target, "writer-$index".repeat(4096))
                }
            }
            start.countDown()
            tasks.forEach { it.get(5, TimeUnit.SECONDS) }

            val result = target.readText()
            assertTrue((0 until 8).any { result == "writer-$it".repeat(4096) })
            assertFalse(root.list().orEmpty().any { it.endsWith(".tmp") })
        } finally {
            pool.shutdownNow()
            root.deleteRecursively()
        }
    }
}
