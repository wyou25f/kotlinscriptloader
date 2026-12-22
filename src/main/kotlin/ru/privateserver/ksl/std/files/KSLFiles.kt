package ru.privateserver.ksl.std.files

import java.io.IOException
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.util.UUID

/** Root-confined file operations for scripts. Symbolic links are rejected to prevent escapes. */
object KSLFiles {
    private const val DEFAULT_MAX_BYTES = 1024L * 1024
    private const val MAX_ALLOWED_BYTES = 16L * 1024 * 1024

    @JvmStatic
    fun resolve(root: Path, relativePath: String): Path {
        require(relativePath.isNotBlank()) { "relativePath must not be blank" }
        val input = relativePath.replace('\\', '/')
        require(!input.startsWith("/") && !Regex("^[A-Za-z]:").containsMatchIn(input)) {
            "Absolute paths are not allowed"
        }
        val base = root.toAbsolutePath().normalize()
        require(Files.exists(base, LinkOption.NOFOLLOW_LINKS)) { "Root directory does not exist" }
        require(!Files.isSymbolicLink(base)) { "Root directory must not be a symbolic link" }
        require(Files.isDirectory(base, LinkOption.NOFOLLOW_LINKS)) { "Root path must be a directory" }
        val realBase = base.toRealPath()
        val candidate = realBase.resolve(input).normalize()
        require(candidate.startsWith(realBase) && candidate != realBase) {
            "Path escapes the configured root"
        }
        var current = realBase
        for (part in realBase.relativize(candidate)) {
            current = current.resolve(part)
            require(!Files.isSymbolicLink(current)) { "Symbolic links are not allowed: $part" }
        }
        return candidate
    }

    @JvmStatic
    @JvmOverloads
    @Throws(IOException::class)
    fun readText(
        root: Path,
        relativePath: String,
        maxBytes: Long = DEFAULT_MAX_BYTES,
        charset: Charset = StandardCharsets.UTF_8
    ): String {
        require(maxBytes in 1..MAX_ALLOWED_BYTES) { "maxBytes must be in 1..$MAX_ALLOWED_BYTES" }
        val path = resolve(root, relativePath)
        require(Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) { "Path is not a regular file" }

        // Read at most maxBytes + 1 so a concurrent file growth cannot bypass the memory limit.
        val capacity = Math.toIntExact(maxBytes + 1)
        val buffer = ByteBuffer.allocate(capacity)
        Files.newByteChannel(path, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS).use { channel ->
            while (buffer.hasRemaining() && channel.read(buffer) >= 0) Unit
        }
        require(buffer.position().toLong() <= maxBytes) { "File exceeds the $maxBytes byte read limit" }
        buffer.flip()
        return charset.newDecoder().decode(buffer).toString()
    }

    @JvmStatic
    @JvmOverloads
    @Throws(IOException::class)
    fun writeTextAtomic(
        root: Path,
        relativePath: String,
        content: String,
        maxBytes: Long = DEFAULT_MAX_BYTES,
        charset: Charset = StandardCharsets.UTF_8
    ): Path {
        require(maxBytes in 1..MAX_ALLOWED_BYTES) { "maxBytes must be in 1..$MAX_ALLOWED_BYTES" }
        val path = resolve(root, relativePath)
        val parent = path.parent ?: throw IllegalArgumentException("Target must have a parent directory")
        Files.createDirectories(parent)
        resolve(root, relativePath)
        val temp = parent.resolve(".ksl-" + UUID.randomUUID().toString() + ".tmp")
        try {
            Files.newByteChannel(
                temp,
                StandardOpenOption.CREATE_NEW,
                StandardOpenOption.WRITE,
                LinkOption.NOFOLLOW_LINKS
            ).use { channel ->
                writeEncodedBounded(channel, content, charset, maxBytes)
            }
            // Revalidate immediately before replacement to reject links introduced during the write.
            resolve(root, relativePath)
            try {
                Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temp)
        }
        return path
    }

    private fun writeEncodedBounded(
        channel: java.nio.channels.WritableByteChannel,
        content: String,
        charset: Charset,
        maxBytes: Long
    ) {
        // Stream encoding into a fixed-size buffer so oversized strings never create an
        // unbounded intermediate byte array.
        val encoder = charset.newEncoder()
            .onMalformedInput(CodingErrorAction.REPLACE)
            .onUnmappableCharacter(CodingErrorAction.REPLACE)
        val input = CharBuffer.wrap(content)
        val output = ByteBuffer.allocate(8 * 1024)
        var written = 0L

        fun drain() {
            output.flip()
            val produced = output.remaining().toLong()
            require(written + produced <= maxBytes) {
                "Content exceeds the $maxBytes byte write limit"
            }
            while (output.hasRemaining()) channel.write(output)
            written += produced
            output.clear()
        }

        while (true) {
            val result = encoder.encode(input, output, true)
            drain()
            if (result.isError) result.throwException()
            if (result.isUnderflow) break
        }
        while (true) {
            val result = encoder.flush(output)
            drain()
            if (result.isError) result.throwException()
            if (result.isUnderflow) break
        }
    }

}

fun Path.kslResolve(relativePath: String): Path = KSLFiles.resolve(this, relativePath)
fun Path.kslReadText(relativePath: String, maxBytes: Long = 1024L * 1024): String =
    KSLFiles.readText(this, relativePath, maxBytes)
fun Path.kslWriteText(relativePath: String, content: String, maxBytes: Long = 1024L * 1024): Path =
    KSLFiles.writeTextAtomic(this, relativePath, content, maxBytes)
