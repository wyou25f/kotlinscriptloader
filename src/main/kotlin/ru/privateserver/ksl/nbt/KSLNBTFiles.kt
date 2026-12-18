package ru.privateserver.ksl.nbt

import de.tr7zw.changeme.nbtapi.NBT
import ru.privateserver.ksl.storage.KSLAtomicFileWriter
import java.io.FilterInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Binary .nbt file I/O backed by Item-NBT-API.
 *
 * Files are read into detached KSL documents: editing the returned document never
 * mutates a live Bukkit object. Writes go through a sibling temp file and atomic move.
 */
object KSLNBTFiles {
    const val DEFAULT_MAX_FILE_BYTES: Long = 16L * 1024L * 1024L
    const val DEFAULT_MAX_DECOMPRESSED_BYTES: Long = 64L * 1024L * 1024L

    /**
     * Reads a gzip-compressed binary NBT compound file.
     *
     * Item-NBT-API's NBT.readNBT expects the compressed NBT stream and internally
     * constructs its own GZIPInputStream. To enforce a decompressed-byte budget before
     * NMS allocates arrays, this method first expands into a bounded temporary file,
     * then recompresses that bounded payload for the NBT-API parser.
     *
     * Returns null only when the path does not exist.
     */
    @JvmOverloads
    fun load(
        file: File,
        limits: KSLNBTLimits = KSLNBTLimits.DEFAULT,
        maxFileBytes: Long = DEFAULT_MAX_FILE_BYTES,
        maxDecompressedBytes: Long = DEFAULT_MAX_DECOMPRESSED_BYTES
    ): KSLNBTDocument? {
        require(maxFileBytes in 1L..256L * 1024L * 1024L) {
            "maxFileBytes must be between 1 byte and 256 MiB"
        }
        require(maxDecompressedBytes in 1L..512L * 1024L * 1024L) {
            "maxDecompressedBytes must be between 1 byte and 512 MiB"
        }
        if (!file.exists()) return null
        require(file.isFile) { "NBT path is not a regular file: $file" }
        val size = Files.size(file.toPath())
        require(size in 1..maxFileBytes) {
            "NBT file size $size is outside the allowed range 1..$maxFileBytes bytes"
        }

        var decodedTemporary: Path? = null
        var parserTemporary: Path? = null
        var primaryFailure: Throwable? = null
        try {
            // Track each file immediately after creation. If creating the second file
            // fails, the first one is still removed by the finally block.
            val decodedPath = Files.createTempFile("ksl-nbt-decoded-", ".tmp")
            decodedTemporary = decodedPath
            val parserPath = Files.createTempFile("ksl-nbt-parser-", ".gz")
            parserTemporary = parserPath

            Files.newInputStream(file.toPath()).use { fileInput ->
                val boundedFileInput = KSLNBTBoundedInputStream(fileInput, maxFileBytes, "NBT file")
                GZIPInputStream(boundedFileInput).use { gzipInput ->
                    KSLNBTBoundedInputStream(
                        gzipInput,
                        maxDecompressedBytes,
                        "decompressed NBT data"
                    ).use { boundedDecodedInput ->
                        Files.newOutputStream(decodedPath).use { output ->
                            boundedDecodedInput.copyTo(output)
                        }
                    }
                }
            }

            // The NBT-API parser requires GZIP input. Recompress only after the
            // decompressed payload has passed its strict byte budget.
            Files.newInputStream(decodedPath).use { decodedInput ->
                GZIPOutputStream(Files.newOutputStream(parserPath)).use { gzipOutput ->
                    decodedInput.copyTo(gzipOutput)
                }
            }

            val snbt = Files.newInputStream(parserPath).use { parserInput ->
                NBT.readNBT(parserInput).toString()
            }
            KSLNBTSnbtPolicy.validate(snbt, limits)
            return KSLNBTDocument.fromCanonical(snbt, limits)
        } catch (error: Exception) {
            val wrapped = IllegalArgumentException(
                "Could not read binary NBT file '${file.name}': ${error.message}",
                error
            )
            primaryFailure = wrapped
            throw wrapped
        } catch (error: Throwable) {
            primaryFailure = error
            throw error
        } finally {
            var cleanupFailure: IOException? = null
            fun deleteTemporary(path: Path?) {
                if (path == null) return
                try {
                    Files.deleteIfExists(path)
                } catch (error: Exception) {
                    val cleanupError = IOException("Could not delete temporary NBT file '$path'", error)
                    val previousFailure = cleanupFailure
                    if (previousFailure == null) cleanupFailure = cleanupError
                    else previousFailure.addSuppressed(cleanupError)
                }
            }

            deleteTemporary(parserTemporary)
            deleteTemporary(decodedTemporary)
            cleanupFailure?.let { cleanupError ->
                val originalFailure = primaryFailure
                if (originalFailure != null) originalFailure.addSuppressed(cleanupError)
                else throw cleanupError
            }
        }
    }

    /** Returns validated SNBT using the document's own configured limits. */
    internal fun contentForSave(document: KSLNBTDocument): String =
        document.snbt().also { KSLNBTSnbtPolicy.validate(it, document.limits) }

    /** Writes the detached document as a binary NBT file. Existing target survives a failed write. */
    fun save(file: File, document: KSLNBTDocument) {
        val snbt = contentForSave(document)
        try {
            KSLAtomicFileWriter.writeFile(file) { temporary ->
                NBT.writeFile(temporary, NBT.parseNBT(snbt))
            }
        } catch (error: Exception) {
            throw IOException("Could not write binary NBT file '${file.name}': ${error.message}", error)
        }
    }
}

/**
 * Counts bytes actually consumed, not just the file length observed before opening.
 * This closes the size-check/open race and also bounds bytes produced by GZIPInputStream.
 */
internal class KSLNBTBoundedInputStream(
    input: InputStream,
    private val maximumBytes: Long,
    private val description: String
) : FilterInputStream(input) {
    private var consumedBytes = 0L

    init {
        require(maximumBytes > 0L) { "maximumBytes must be positive" }
    }

    override fun read(): Int {
        if (consumedBytes >= maximumBytes) {
            val extra = super.read()
            if (extra == -1) return -1
            throw IOException("$description exceeds the configured limit of $maximumBytes bytes")
        }
        val value = super.read()
        if (value >= 0) consumedBytes++
        return value
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (offset < 0 || length < 0 || length > buffer.size - offset) {
            throw IndexOutOfBoundsException("Invalid buffer range")
        }
        if (length == 0) return 0
        if (consumedBytes >= maximumBytes) return read().let { value ->
            if (value < 0) -1 else {
                buffer[offset] = value.toByte()
                1
            }
        }

        val remaining = maximumBytes - consumedBytes
        val allowedLength = minOf(length.toLong(), remaining).toInt()
        val count = super.read(buffer, offset, allowedLength)
        if (count > 0) consumedBytes += count
        return count
    }

    override fun skip(count: Long): Long {
        if (count <= 0L) return 0L
        val remaining = maximumBytes - consumedBytes
        if (remaining <= 0L) {
            read()
            return 0L
        }
        val skipped = super.skip(minOf(count, remaining))
        consumedBytes += skipped
        return skipped
    }
}
