package com.example.utils

import android.content.Context
import android.net.Uri
import java.io.File

/**
 * Local-only storage for receipt/invoice images attached to debts and payments.
 * Files live in `filesDir/attachments/<generated-name>.jpg`; the DB stores only
 * the file name so backups and restores are independent of absolute paths.
 */
object AttachmentStore {

    const val DIR_NAME = "attachments"

    fun dir(context: Context): File =
        File(context.filesDir, DIR_NAME).apply { if (!exists()) mkdirs() }

    /** Resolves a stored attachment name/path to an existing file, or null. */
    fun resolve(context: Context, path: String?): File? {
        val name = fileName(path) ?: return null
        val file = File(dir(context), name)
        return file.takeIf { it.exists() && it.length() > 0 }
    }

    /** Keeps only the base file name (ignores legacy absolute paths). */
    fun fileName(path: String?): String? =
        path?.trim()?.takeIf { it.isNotEmpty() }?.let { File(it).name }?.takeIf { it.isNotEmpty() }

    /**
     * Copies an image picked from gallery/camera into app-private storage.
     * Returns the generated file name to store in `attachmentPath`, or null on failure.
     */
    fun saveFromUri(context: Context, uri: Uri, prefix: String): String? {
        return try {
            val safePrefix = prefix.ifBlank { "attachment" }
            val name = "${safePrefix}_${System.currentTimeMillis()}.jpg"
            val dest = File(dir(context), name)
            val input = context.contentResolver.openInputStream(uri) ?: return null
            input.use { src ->
                dest.outputStream().use { out -> src.copyTo(out) }
            }
            if (dest.exists() && dest.length() > 0) {
                name
            } else {
                dest.delete()
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    /** Saves raw bytes (used when restoring a ZIP backup) and returns the stored name. */
    fun saveBytes(context: Context, name: String, bytes: ByteArray): String? {
        return try {
            val base = fileName(name) ?: return null
            if (bytes.isEmpty()) return null
            val dest = File(dir(context), base)
            dest.outputStream().use { it.write(bytes) }
            if (dest.exists() && dest.length() > 0) base else null
        } catch (_: Exception) {
            null
        }
    }

    fun readBytes(context: Context, path: String?): ByteArray? {
        val file = resolve(context, path) ?: return null
        return try {
            file.readBytes()
        } catch (_: Exception) {
            null
        }
    }

    fun delete(context: Context, path: String?) {
        val name = fileName(path) ?: return
        try {
            File(dir(context), name).delete()
        } catch (_: Exception) {
        }
    }

    fun clearAll(context: Context) {
        try {
            dir(context).listFiles()?.forEach { it.delete() }
        } catch (_: Exception) {
        }
    }
}
