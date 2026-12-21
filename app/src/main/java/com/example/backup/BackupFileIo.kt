package com.example.backup

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Storage Access Framework plumbing: reads and writes backup bytes directly
 * through [ContentResolver] streams (no unencrypted temp copies on disk),
 * detects the file kind from its content, and deletes incomplete files.
 */
object BackupFileIo {

    enum class BackupKind(val mime: String, val extension: String) {
        AZM("application/octet-stream", "azm"),
        JSON("application/json", "json")
    }

    /** Suggested file name: `diwani_backup_yyyyMMdd_HHmmss.azm|.json`. */
    fun suggestedFileName(kind: BackupKind, nowMillis: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(nowMillis))
        return "diwani_backup_$stamp.${kind.extension}"
    }

    /**
     * Detects the backup kind from the content itself (never from the
     * extension or MIME). Returns null when the bytes are not a backup.
     */
    fun detectKind(bytes: ByteArray): BackupKind? = when {
        AzmCodec.hasMagic(bytes) -> BackupKind.AZM
        looksLikeJson(bytes) -> BackupKind.JSON
        else -> null
    }

    /** `{` as the first significant byte (allowing a UTF-8 BOM and whitespace). */
    private fun looksLikeJson(bytes: ByteArray): Boolean {
        var i = 0
        // UTF-8 BOM
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            i = 3
        }
        while (i < bytes.size && bytes[i].toChar().let { it == ' ' || it == '\t' || it == '\n' || it == '\r' }) i++
        return i < bytes.size && bytes[i] == '{'.code.toByte()
    }

    /** Reads the whole stream, refusing anything larger than [maxBytes]. */
    fun readAll(resolver: ContentResolver, uri: Uri, maxBytes: Long): ByteArray {
        val stream = try {
            resolver.openInputStream(uri) ?: throw BackupException(BackupError.IO_ERROR)
        } catch (e: SecurityException) {
            throw BackupException(BackupError.SAF_PERMISSION, e)
        } catch (e: IOException) {
            throw BackupException(BackupError.IO_ERROR, e)
        }
        return try {
            stream.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (out.size().toLong() + read > maxBytes) {
                        throw BackupException(BackupError.FILE_TOO_LARGE)
                    }
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            }
        } catch (e: SecurityException) {
            throw BackupException(BackupError.SAF_PERMISSION, e)
        } catch (e: IOException) {
            throw BackupException(BackupError.IO_ERROR, e)
        }
    }

    /** Writes [bytes] to [uri] through a ContentResolver output stream. */
    fun writeAll(resolver: ContentResolver, uri: Uri, bytes: ByteArray) {
        try {
            val stream = resolver.openOutputStream(uri, "wt")
                ?: throw BackupException(BackupError.IO_ERROR)
            stream.use { it.write(bytes) }
        } catch (e: SecurityException) {
            throw BackupException(BackupError.SAF_PERMISSION, e)
        } catch (e: IOException) {
            // Includes "no space left on device"; mapped to one clear message.
            throw BackupException(BackupError.IO_ERROR, e)
        }
    }

    /** Best-effort delete of a failed/partial document (never throws). */
    fun deleteQuietly(resolver: ContentResolver, uri: Uri) {
        try {
            DocumentsContract.deleteDocument(resolver, uri)
        } catch (_: Exception) {
            // The file may already be gone or the provider may not support it.
        }
    }

    /**
     * Strict UTF-8 decode: malformed bytes are rejected instead of being
     * silently replaced with U+FFFD.
     */
    fun decodeUtf8(bytes: ByteArray): String = try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    } catch (_: CharacterCodingException) {
        throw BackupException(BackupError.INVALID_JSON)
    }

    /** Context helper for the ViewModel (keeps ContentResolver usage in one place). */
    fun resolverOf(context: Context): ContentResolver = context.applicationContext.contentResolver
}
