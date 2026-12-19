package com.example.utils

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Minimal pure-JVM ZIP reader/writer used by the full backup archive
 * (`backup.json` plus attachment images under `attachments/`). No Android dependencies.
 */
object BackupArchive {

    const val BACKUP_JSON_ENTRY = "backup.json"
    const val ATTACHMENTS_PREFIX = "attachments/"

    // Guard against zip bombs and OOM when reading untrusted archives.
    private const val MAX_ENTRY_BYTES = 12 * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 96 * 1024 * 1024

    data class BackupZip(val jsonBytes: ByteArray, val attachmentCount: Int)

    fun buildZip(entries: List<Pair<String, ByteArray>>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            for ((name, data) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(data)
                zos.closeEntry()
            }
        }
        return out.toByteArray()
    }

    /**
     * Streams one entry at a time so large attachment archives never sit entirely
     * in memory. When [onAttachment] is provided each `attachments/...` entry is
     * passed to it immediately and then discarded.
     */
    fun readBackupZip(
        bytes: ByteArray,
        onAttachment: ((name: String, data: ByteArray) -> Unit)? = null
    ): BackupZip? {
        return try {
            var backupJson: ByteArray? = null
            var fallbackJson: ByteArray? = null
            var attachmentCount = 0
            var total = 0
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (entry.isDirectory) continue
                    val entryOut = ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (true) {
                        val read = zis.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_TOTAL_BYTES || entryOut.size() + read > MAX_ENTRY_BYTES) return null
                        entryOut.write(buffer, 0, read)
                    }
                    val data = entryOut.toByteArray()
                    val name = entry.name
                    when {
                        name == BACKUP_JSON_ENTRY -> backupJson = data
                        name.endsWith(".json", ignoreCase = true) && fallbackJson == null -> fallbackJson = data
                        name.startsWith(ATTACHMENTS_PREFIX) -> {
                            attachmentCount++
                            onAttachment?.invoke(name, data)
                        }
                    }
                    zis.closeEntry()
                }
            }
            val json = backupJson ?: fallbackJson ?: return null
            BackupZip(jsonBytes = json, attachmentCount = attachmentCount)
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        }
    }

    /** Reads all entries into memory (used by small archive tests/utilities). */
    fun readZip(bytes: ByteArray): Map<String, ByteArray>? {
        return try {
            val result = LinkedHashMap<String, ByteArray>()
            var total = 0
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (entry.isDirectory) continue
                    val entryOut = ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (true) {
                        val read = zis.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_TOTAL_BYTES || entryOut.size() + read > MAX_ENTRY_BYTES) return null
                        entryOut.write(buffer, 0, read)
                    }
                    result[entry.name] = entryOut.toByteArray()
                    zis.closeEntry()
                }
            }
            result
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        }
    }
}
