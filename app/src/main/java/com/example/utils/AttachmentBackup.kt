package com.example.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.backup.Base64Codec
import com.example.data.Debt
import com.example.data.Payment
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Embeds receipt/invoice images into backup files and writes them back on
 * restore. Images are compressed before export (max edge [MAX_DIMENSION] px,
 * JPEG quality [JPEG_QUALITY]) so a multi-megabyte photo becomes ~150-250 KB.
 *
 * Every operation here is best-effort and **never throws**: attachment
 * problems must not break a backup or a restore (the seven tables are the
 * contract; images are a bonus).
 */
object AttachmentBackup {

    /** Longest edge kept when re-encoding an image for a backup. */
    const val MAX_DIMENSION = 1600

    /** JPEG quality used when re-encoding an image for a backup. */
    const val JPEG_QUALITY = 70

    /**
     * Collects every image referenced by [debts]/[payments] as
     * file name → Base64. Missing or unreadable files are skipped.
     */
    fun collect(context: Context, debts: List<Debt>, payments: List<Payment>): Map<String, String> {
        val names = buildSet {
            debts.forEach { debt -> AttachmentStore.fileName(debt.attachmentPath)?.let { add(it) } }
            payments.forEach { payment -> AttachmentStore.fileName(payment.attachmentPath)?.let { add(it) } }
        }
        if (names.isEmpty()) return emptyMap()

        val result = linkedMapOf<String, String>()
        for (name in names) {
            try {
                val file = AttachmentStore.resolve(context, name) ?: continue
                val compressed = compress(file) ?: continue
                if (compressed.isEmpty()) continue
                result[name] = Base64Codec.encode(compressed)
            } catch (_: Exception) {
                // Best-effort: one bad file never breaks the backup.
            }
        }
        return result
    }

    /**
     * Writes restored images back into `filesDir/attachments/`.
     * Names that are not plain file names are skipped (a crafted file must
     * not be able to write outside the attachments directory), and existing
     * files are left untouched — same name means same capture, and skipping
     * keeps a failed restore from damaging local images.
     */
    fun writeBack(context: Context, files: Map<String, ByteArray>) {
        if (files.isEmpty()) return
        val dir = AttachmentStore.dir(context)
        for ((name, bytes) in files) {
            try {
                if (name.isEmpty() || name.length > 255) continue
                if (name == "." || name == "..") continue
                if (name.contains('/') || name.contains('\\')) continue
                if (name.any { it.code < 32 }) continue
                if (bytes.isEmpty()) continue
                val dest = File(dir, name)
                if (dest.exists()) continue
                dest.outputStream().use { it.write(bytes) }
            } catch (_: Exception) {
                // Best-effort: a failed image never breaks the restore.
            }
        }
    }

    /**
     * Compresses [file] for embedding: downscale to at most [MAX_DIMENSION]
     * px on the longest edge and re-encode as JPEG at [JPEG_QUALITY].
     * Returns the compressed bytes, or the original bytes when re-encoding
     * fails or would not make the file smaller. Never throws.
     */
    fun compress(file: File): ByteArray? {
        return try {
            val original = file.readBytes()
            if (original.isEmpty()) return null

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return original // not a decodable image: store as-is
            }

            var sample = 1
            while (bounds.outWidth / sample > MAX_DIMENSION ||
                bounds.outHeight / sample > MAX_DIMENSION
            ) {
                sample *= 2
            }
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val bitmap = BitmapFactory.decodeFile(file.absolutePath, options)
                ?: return original

            val out = ByteArrayOutputStream()
            val ok = bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            bitmap.recycle()
            if (!ok) return original

            val compressed = out.toByteArray()
            // Never inflate: keep the smaller of the two.
            if (compressed.isEmpty() || compressed.size >= original.size) original
            else compressed
        } catch (_: Exception) {
            null
        }
    }
}
