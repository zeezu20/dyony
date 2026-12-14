package com.example.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.media.ExifInterface
import android.net.Uri
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

/**
 * Fully on-device OCR pipeline.
 *
 * Trained data lives inside `assets/tessdata` and is copied once to app-private
 * storage, which is the only location Tesseract can read from on Android 10+.
 * No network call is made at any point.
 */
object InvoiceOcrEngine {

    private const val TESS_ROOT = "tesseract"
    private const val ASSET_VERSION = 1
    private const val MAX_DIMENSION = 2400
    private const val TARGET_WIDTH = 1800
    private const val PREFS = "diwani_ocr_prefs"
    private const val KEY_ASSET_VERSION = "tessdata_version"

    private val lock = Any()

    data class Progress(val fraction: Float, val message: String)

    suspend fun recognize(
        context: Context,
        uri: Uri,
        onProgress: ((Progress) -> Unit)? = null
    ): String = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val root = File(context.filesDir, TESS_ROOT)
            ensureTrainedData(context, root)
            onProgress?.invoke(Progress(0.12f, "فتح الصورة..."))

            val original = decodeBitmap(context, uri)
                ?: throw IllegalStateException("تعذر فتح الصورة المختارة. جرّب صورة أخرى.")

            onProgress?.invoke(Progress(0.28f, "تحسين وضوح الصورة..."))
            val prepared = preprocess(original)

            val api = TessBaseAPI()
            try {
                onProgress?.invoke(Progress(0.4f, "تهيئة محرك القراءة العربية..."))
                if (!api.init(root.absolutePath, "ara+eng")) {
                    throw IllegalStateException("تعذر تهيئة محرك القراءة. أعد تشغيل التطبيق ثم حاول مجدداً.")
                }
                api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
                api.setImage(prepared)
                onProgress?.invoke(Progress(0.62f, "قراءة النص من الصورة..."))
                val text = api.getUTF8Text().orEmpty()
                onProgress?.invoke(Progress(0.92f, "استخراج بيانات الفاتورة..."))
                text
            } finally {
                api.recycle()
                if (prepared !== original && !prepared.isRecycled) prepared.recycle()
                if (!original.isRecycled) original.recycle()
            }
        }
    }

    // ------------------------------------------------------------ traineddata

    private fun ensureTrainedData(context: Context, root: File) {
        val dataDir = File(root, "tessdata").apply { mkdirs() }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val installedVersion = prefs.getInt(KEY_ASSET_VERSION, 0)

        val languages = listOf("ara", "eng")
        for (language in languages) {
            val target = File(dataDir, "$language.traineddata")
            val needsCopy = installedVersion < ASSET_VERSION || !target.exists() || target.length() < 1024
            if (needsCopy) {
                copyAsset(context, "tessdata/$language.traineddata", target)
            }
        }
        prefs.edit().putInt(KEY_ASSET_VERSION, ASSET_VERSION).apply()
    }

    private fun copyAsset(context: Context, assetPath: String, target: File) {
        target.parentFile?.mkdirs()
        val temp = File(target.parentFile, "${target.name}.tmp")
        try {
            context.assets.open(assetPath).use { input ->
                FileOutputStream(temp).use { output -> input.copyTo(output, DEFAULT_BUFFER_SIZE) }
            }
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
        } catch (e: Exception) {
            temp.delete()
            throw IllegalStateException("تعذر تجهيز ملفات القراءة العربية على الجهاز.", e)
        }
    }

    // --------------------------------------------------------------- bitmaps

    private fun decodeBitmap(context: Context, uri: Uri): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sampleSize * 2) >= MAX_DIMENSION) {
            sampleSize *= 2
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        var bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null

        val orientation = try {
            resolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }

        if (orientation != ExifInterface.ORIENTATION_NORMAL) {
            val matrix = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    matrix.postRotate(90f)
                    matrix.postScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    matrix.postRotate(270f)
                    matrix.postScale(-1f, 1f)
                }
            }
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated !== bitmap) bitmap.recycle()
            bitmap = rotated
        }
        return bitmap
    }

    /**
     * Scales small phone photos up, converts to grayscale and lifts contrast.
     * Arabic glyphs are thin, so mild contrast beats harsh binarization.
     */
    private fun preprocess(source: Bitmap): Bitmap {
        val scale = min(2.5f, max(1f, TARGET_WIDTH.toFloat() / source.width.toFloat()))
        val width = (source.width * scale).toInt().coerceAtLeast(1)
        val height = (source.height * scale).toInt().coerceAtLeast(1)

        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val matrix = ColorMatrix()
        matrix.setSaturation(0f)
        val contrast = 1.35f
        val translate = (-0.5f * contrast + 0.5f) * 255f
        matrix.postConcat(
            ColorMatrix(
                floatArrayOf(
                    contrast, 0f, 0f, 0f, translate,
                    0f, contrast, 0f, 0f, translate,
                    0f, 0f, contrast, 0f, translate,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        paint.colorFilter = ColorMatrixColorFilter(matrix)
        canvas.drawBitmap(source, null, Rect(0, 0, width, height), paint)
        return output
    }
}
