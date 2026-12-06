package ru.privateserver.ksl.nbt

import org.bukkit.Bukkit
import org.bukkit.plugin.java.JavaPlugin
import java.io.File
import java.nio.file.Files
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.util.zip.GZIPOutputStream

/**
 * Runs NBT binary-file checks inside a real Paper server.
 *
 * MockBukkit intentionally remains the fast unit-test environment; this runner exists
 * for Item-NBT-API operations that need the live Minecraft/NMS runtime.
 */
class KSLNBTFilesPaperIntegrationPlugin : JavaPlugin() {
    override fun onEnable() {
        if (!dataFolder.exists() && !dataFolder.mkdirs()) {
            error("Could not create integration-test data directory: $dataFolder")
        }

        server.scheduler.runTask(this, Runnable { runIntegrationChecks() })
    }

    private fun runIntegrationChecks() {
        try {
            val kslPlugin = requireNotNull(Bukkit.getPluginManager().getPlugin("KotlinScriptLoader")) {
                "KotlinScriptLoader dependency was not loaded"
            }
            check(kslPlugin.isEnabled) { "KotlinScriptLoader did not enable successfully" }

            val directory = Files.createTempDirectory(dataFolder.toPath(), "nbt-binary-").toFile()
            try {
                val file = File(directory, "roundtrip.nbt")
                val original = KSLNBTEngine.parse(
                    """{owner:"PaperIntegration",stats:{level:4},values:[I;1,2,3]}"""
                )

                KSLNBTFiles.save(file, original)
                check(file.isFile && file.length() > 0L) {
                    "KSLNBTFiles.save did not create a non-empty binary NBT file"
                }

                val loaded = requireNotNull(KSLNBTFiles.load(file)) {
                    "KSLNBTFiles.load returned null for an existing file"
                }
                check(loaded.read { string("owner") } == "PaperIntegration") {
                    "String value did not survive binary NBT round-trip"
                }
                check(loaded.read { intAt("stats.level") } == 4) {
                    "Nested integer did not survive binary NBT round-trip"
                }

                loaded.edit { setIntAt("stats.level", 5) }
                check(original.read { intAt("stats.level") } == 4) {
                    "Editing the loaded document mutated the original detached document"
                }
                check(loaded.read { intAt("stats.level") } == 5) {
                    "Detached document edit was not applied"
                }

                KSLNBTFiles.save(file, loaded)
                val persisted = requireNotNull(KSLNBTFiles.load(file))
                check(persisted.read { intAt("stats.level") } == 5) {
                    "Updated NBT document was not persisted"
                }

                var nestedEditRejected = false
                persisted.edit {
                    setIntAt("stats.level", 6)
                    try {
                        persisted.edit { setIntAt("stats.level", 7) }
                    } catch (_: IllegalStateException) {
                        nestedEditRejected = true
                    }
                }
                check(nestedEditRejected) {
                    "A nested edit on the same NBT document was not rejected"
                }
                check(persisted.read { intAt("stats.level") } == 6) {
                    "Rejected nested edit overwrote the outer edit"
                }

                val listCompound = KSLNBTCompound.empty()
                listCompound.setStringList("labels", listOf("stable", "data"))
                var listSourceFailed = false
                val throwingValues = Iterable<String> {
                    object : Iterator<String> {
                        private var index = 0
                        override fun hasNext(): Boolean = index < 2
                        override fun next(): String {
                            if (index++ == 0) return "replacement"
                            throw IllegalStateException("intentional iterable failure")
                        }
                    }
                }
                try {
                    listCompound.setStringList("labels", throwingValues)
                } catch (_: IllegalStateException) {
                    listSourceFailed = true
                }
                check(listSourceFailed) { "A failing list source unexpectedly completed" }
                check(listCompound.stringList("labels") == listOf("stable", "data")) {
                    "A failed list-source iteration partially replaced existing NBT values"
                }

                val beforeFailedEdit = persisted.snbt()
                var failedEditRejected = false
                try {
                    persisted.edit {
                        setIntAt("stats.level", 99)
                        throw IllegalStateException("intentional integration-test rollback")
                    }
                } catch (_: IllegalStateException) {
                    failedEditRejected = true
                }
                check(failedEditRejected) { "A failing edit unexpectedly completed" }
                check(persisted.snbt() == beforeFailedEdit) {
                    "Failed document edit changed the published SNBT"
                }

                // A tiny gzip file expands into a large NBT byte-array payload.
                // The decoded-byte budget must stop it before the NBT parser allocates the array.
                val expandedFile = File(directory, "expanded-limit.nbt")
                val expandedNbt = ByteArrayOutputStream().use { bytes ->
                    DataOutputStream(bytes).use { data ->
                        data.writeByte(10) // root compound
                        data.writeUTF("")
                        data.writeByte(7) // byte array
                        data.writeUTF("payload")
                        data.writeInt(16_384)
                        data.write(ByteArray(16_384) { 1 })
                        data.writeByte(0) // end compound
                    }
                    bytes.toByteArray()
                }
                GZIPOutputStream(expandedFile.outputStream()).use { gzip ->
                    gzip.write(expandedNbt)
                }
                var expansionRejected = false
                try {
                    KSLNBTFiles.load(expandedFile, maxDecompressedBytes = 1_024)
                } catch (_: IllegalArgumentException) {
                    expansionRejected = true
                }
                check(expansionRejected) {
                    "Compressed NBT exceeding the decompressed-byte budget was accepted"
                }

                val beforeRejectedSave = file.readBytes()
                val invalidDocument = KSLNBTDocument.fromCanonical("{unfinished", KSLNBTLimits.DEFAULT)
                var rejected = false
                try {
                    KSLNBTFiles.save(file, invalidDocument)
                } catch (_: IllegalArgumentException) {
                    rejected = true
                }
                check(rejected) { "Invalid SNBT was accepted for binary file save" }
                check(file.readBytes().contentEquals(beforeRejectedSave)) {
                    "Rejected save changed the existing binary NBT file"
                }
            } finally {
                directory.deleteRecursively()
            }

            complete(success = true)
        } catch (failure: Throwable) {
            logger.severe("[KSL-PAPER-IT] FAILED: " + failure.stackTraceToString())
            complete(success = false)
        }
    }

    private fun complete(success: Boolean) {
        val marker = File(dataFolder, "result.txt")
        marker.writeText(if (success) "PASS\n" else "FAIL\n")
        if (success) {
            logger.info("[KSL-PAPER-IT] PASSED")
        } else {
            logger.severe("[KSL-PAPER-IT] FAILED")
        }
        Bukkit.shutdown()
    }
}
