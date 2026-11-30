package ru.privateserver.ksl.nbt

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import java.nio.file.Files

class KSLNBTFilesTest {

    @Test
    fun missingFileReturnsNullAndOversizedFilesAreRejected() {
        val directory = Files.createTempDirectory("ksl-nbt-limits").toFile()
        try {
            assertNull(KSLNBTFiles.load(File(directory, "missing.nbt")))
            assertThrows(IllegalArgumentException::class.java) {
                KSLNBTFiles.load(File(directory, "missing-invalid-limit.nbt"), maxFileBytes = 0)
            }
            assertThrows(IllegalArgumentException::class.java) {
                KSLNBTFiles.load(directory)
            }
            val oversized = File(directory, "oversized.nbt")
            oversized.writeBytes(ByteArray(32))
            assertThrows(IllegalArgumentException::class.java) {
                KSLNBTFiles.load(oversized, maxFileBytes = 16)
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun boundedInputStreamAllowsExactLimitAndRejectsAdditionalBytes() {
        KSLNBTBoundedInputStream(
            ByteArrayInputStream(byteArrayOf(1, 2, 3)),
            3,
            "test data"
        ).use { input ->
            assertEquals(listOf<Byte>(1, 2, 3), input.readBytes().toList())
        }

        assertThrows(IOException::class.java) {
            KSLNBTBoundedInputStream(
                ByteArrayInputStream(byteArrayOf(1, 2, 3, 4)),
                3,
                "test data"
            ).use { it.readBytes() }
        }
    }

    @Test
    fun boundedInputStreamCountsSkippedBytesAndHonorsArrayRanges() {
        val exact = KSLNBTBoundedInputStream(
            ByteArrayInputStream(byteArrayOf(10, 20, 30, 40)),
            4,
            "test data"
        )
        exact.use { input ->
            assertEquals(0, input.read(ByteArray(2), 1, 0))
            assertEquals(2, input.skip(2))
            val target = ByteArray(4)
            assertEquals(2, input.read(target, 1, 2))
            assertEquals(listOf<Byte>(30, 40), target.slice(1..2))
            assertEquals(-1, input.read())
        }

        assertThrows(IOException::class.java) {
            KSLNBTBoundedInputStream(
                ByteArrayInputStream(byteArrayOf(10, 20, 30, 40, 50)),
                4,
                "test data"
            ).use { input ->
                input.skip(4)
                input.read()
            }
        }

        assertThrows(IndexOutOfBoundsException::class.java) {
            KSLNBTBoundedInputStream(ByteArrayInputStream(byteArrayOf(1)), 1, "test data")
                .read(ByteArray(1), 1, 1)
        }
    }

    @Test
    fun boundedInputStreamLimitsGzipExpansion() {
        val compressed = ByteArrayOutputStream().use { output ->
            GZIPOutputStream(output).use { gzip ->
                gzip.write(ByteArray(16_384) { 42 })
            }
            output.toByteArray()
        }

        assertThrows(IOException::class.java) {
            GZIPInputStream(ByteArrayInputStream(compressed)).use { gzip ->
                KSLNBTBoundedInputStream(gzip, 1_024, "decompressed NBT data").use {
                    it.readBytes()
                }
            }
        }
    }

    @Test
    fun savePreflightHonorsCustomDocumentLimitsLargerThanTheDefault() {
        val payload = "x".repeat(KSLNBTLimits.DEFAULT.maxSnbtCharacters + 32)
        val snbt = """{payload:"$payload"}"""
        val limits = KSLNBTLimits(maxSnbtCharacters = snbt.length + 8)
        val document = KSLNBTDocument.fromCanonical(snbt, limits)

        assertThrows(IllegalArgumentException::class.java) {
            KSLNBTSnbtPolicy.validate(snbt)
        }
        assertEquals(snbt, KSLNBTFiles.contentForSave(document))
    }
}
