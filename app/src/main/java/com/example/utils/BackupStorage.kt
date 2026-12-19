package com.example.utils

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File

/**
 * Saves backup files locally on the device (public Downloads/ديوني on Android 10+
 * via MediaStore, app-specific Downloads on older versions) instead of only
 * offering a share sheet.
 */
object BackupStorage {

    data class SavedBackup(
        val uri: Uri,
        val fileName: String,
        val mimeType: String,
        val displayLocation: String
    )

    private const val FOLDER = "ديوني"

    fun saveToDevice(
        context: Context,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): SavedBackup? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                saveToPublicDownloads(context, fileName, mimeType, bytes)
            } else {
                saveToAppDownloads(context, fileName, mimeType, bytes)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun saveToPublicDownloads(
        context: Context,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): SavedBackup? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        resolver.openOutputStream(uri)?.use { out -> out.write(bytes) }
        val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
        resolver.update(uri, done, null, null)
        return SavedBackup(
            uri = uri,
            fileName = fileName,
            mimeType = mimeType,
            displayLocation = "التنزيلات/$FOLDER/$fileName"
        )
    }

    private fun saveToAppDownloads(
        context: Context,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): SavedBackup? {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        val dir = File(base, FOLDER).apply { mkdirs() }
        val file = File(dir, fileName)
        file.outputStream().use { out -> out.write(bytes) }
        if (!file.exists() || file.length() <= 0) return null
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return SavedBackup(
            uri = uri,
            fileName = fileName,
            mimeType = mimeType,
            displayLocation = file.absolutePath
        )
    }
}
