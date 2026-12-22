package ru.privateserver.ksl.std.files

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.nio.charset.StandardCharsets

class KSLFilesTest {
    @TempDir lateinit var temp: Path

    @Test fun writesAndReadsWithinRoot() {
        val root = Files.createDirectory(temp.resolve("scripts"))
        val target = KSLFiles.writeTextAtomic(root, "data/config.txt", "hello")
        assertEquals(root.resolve("data/config.txt"), target)
        assertEquals("hello", KSLFiles.readText(root, "data/config.txt"))
    }

    @Test fun rejectsTraversalAndAbsolutePaths() {
        val root = Files.createDirectory(temp.resolve("root"))
        assertThrows(IllegalArgumentException::class.java) { KSLFiles.resolve(root, "../outside.txt") }
        assertThrows(IllegalArgumentException::class.java) { KSLFiles.resolve(root, "/etc/passwd") }
        assertThrows(IllegalArgumentException::class.java) { KSLFiles.resolve(root, "C:/Windows/win.ini") }
    }

    @Test fun enforcesReadAndWriteBudgets() {
        val root = Files.createDirectory(temp.resolve("bounded"))
        val target = KSLFiles.writeTextAtomic(root, "large.txt", "safe")
        assertThrows(IllegalArgumentException::class.java) {
            KSLFiles.writeTextAtomic(root, "large.txt", "12345", 4)
        }
        assertThrows(IllegalArgumentException::class.java) {
            KSLFiles.writeTextAtomic(root, "large.txt", "éé", 3)
        }
        assertEquals("safe", KSLFiles.readText(root, "large.txt"))
        Files.write(target, "12345".toByteArray(StandardCharsets.UTF_8))
        assertThrows(IllegalArgumentException::class.java) { KSLFiles.readText(root, "large.txt", 4) }
    }

    @Test fun rejectsSymbolicLinksWhenSupported() {
        val root = Files.createDirectory(temp.resolve("links"))
        val outside = Files.write(temp.resolve("outside.txt"), "secret".toByteArray(StandardCharsets.UTF_8))
        val link = root.resolve("escape.txt")
        try { Files.createSymbolicLink(link, outside) } catch (_: UnsupportedOperationException) { return } catch (_: java.nio.file.FileSystemException) { return } catch (_: SecurityException) { return }
        assertThrows(IllegalArgumentException::class.java) { KSLFiles.readText(root, "escape.txt") }
    }

    @Test fun rejectsMissingRootAndInvalidLimits() {
        assertThrows(IllegalArgumentException::class.java) { KSLFiles.resolve(temp.resolve("missing"), "file.txt") }
        val regularFile = Files.writeString(temp.resolve("not-a-directory"), "data")
        assertThrows(IllegalArgumentException::class.java) { KSLFiles.resolve(regularFile, "child.txt") }
        val root = Files.createDirectory(temp.resolve("limits"))
        assertThrows(IllegalArgumentException::class.java) { KSLFiles.readText(root, "x", 0) }
    }
}
