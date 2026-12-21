package com.example.utils

import android.content.Context
import android.net.Uri
import java.io.File

/**
 * Local-only storage for receipt/invoice images attached to debts and payments.
 * Files live in `filesDir/attachments/<generated-name>.jpg`; the DB stores only
 * the file name, independent of absolute paths.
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
                // Shrink on save (approved plan): max edge 1600 px, JPEG ~70.
                // OCR reads the picked URI before this copy, so accuracy is
                // unaffected; failures keep the original bytes.
                try {
                    val compressed = AttachmentBackup.compress(dest)
                    if (compressed != null && compressed.isNotEmpty() && compressed.size < dest.length()) {
                        dest.outputStream().use { it.write(compressed) }
                    }
                } catch (_: Exception) {
                    // Keep the original image.
                }
                name
            } else {
                dest.delete()
                null
            }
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

}
