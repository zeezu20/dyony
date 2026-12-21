package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.example.ui.theme.DiwaniSizes
import com.example.ui.theme.DiwaniSpacing
import com.example.utils.AttachmentStore
import java.io.File

/** Reads a downsampled bitmap so large receipt photos don't exhaust memory. */
private fun decodeSampled(file: File, reqSize: Int): Bitmap? {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var sample = 1
        while (bounds.outWidth / sample > reqSize || bounds.outHeight / sample > reqSize) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeFile(file.absolutePath, opts)
    } catch (_: Exception) {
        null
    }
}

/** Fullscreen attachment viewer. */
@Composable
fun AttachmentFullscreenDialog(file: File, onDismiss: () -> Unit) {
    val bitmap = remember(file.absolutePath) { decodeSampled(file, 2048) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable { onDismiss() }
                .testTag("attachment_fullscreen"),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "صورة المرفق",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            } else {
                Text("تعذر فتح الصورة", color = Color.White)
            }
        }
    }
}

/**
 * Thumbnail for a stored receipt image. Hidden when the path is blank or the
 * file no longer exists. Tapping opens the fullscreen viewer.
 */
@Composable
fun AttachmentThumbnail(
    path: String?,
    modifier: Modifier = Modifier,
    onRemove: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val file = remember(path) { AttachmentStore.resolve(context, path) }
    if (file == null) return
    var showFullscreen by remember { mutableStateOf(false) }
    val thumb = remember(file.absolutePath) { decodeSampled(file, 256) }

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(8.dp))
                .border(DiwaniSizes.borderWidth, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable { showFullscreen = true }
                .testTag("attachment_thumbnail"),
            contentAlignment = Alignment.Center
        ) {
            if (thumb != null) {
                Image(
                    bitmap = thumb.asImageBitmap(),
                    contentDescription = "صورة مرفقة — اضغط للعرض",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (onRemove != null) {
            IconButton(
                onClick = onRemove,
                modifier = Modifier
                    .size(24.dp)
                    .align(Alignment.TopEnd)
                    .testTag("attachment_remove_btn")
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "إزالة الصورة",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(50))
                        .padding(2.dp)
                )
            }
        }
    }
    if (showFullscreen) {
        AttachmentFullscreenDialog(file = file, onDismiss = { showFullscreen = false })
    }
}

/**
 * Gallery / camera receipt image picker. Copies the chosen image into
 * app-private `filesDir/attachments/` and reports the generated file name.
 */
@Composable
fun AttachmentPickerField(
    attachmentPath: String?,
    prefix: String,
    onPicked: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentOnPicked by rememberUpdatedState(onPicked)
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    fun saveFrom(uri: Uri) {
        val name = AttachmentStore.saveFromUri(context, uri, prefix)
        if (name != null) {
            currentOnPicked(name)
        } else {
            Toast.makeText(context, "تعذر حفظ الصورة المرفقة", Toast.LENGTH_SHORT).show()
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) saveFrom(uri)
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        val temp = pendingCameraFile
        pendingCameraUri = null
        pendingCameraFile = null
        if (success && uri != null) saveFrom(uri)
        try {
            temp?.delete()
        } catch (_: Exception) {
        }
    }

    fun openCamera() {
        try {
            val temp = File(context.cacheDir, "receipt_camera_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", temp)
            pendingCameraFile = temp
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        } catch (_: Exception) {
            Toast.makeText(context, "تعذر فتح الكاميرا", Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
    ) {
        if (attachmentPath.isNullOrBlank()) {
            Text(
                text = "إرفاق صورة للإيصال (اختياري)",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
            ) {
                AttachmentThumbnail(
                    path = attachmentPath,
                    onRemove = { currentOnPicked(null) }
                )
                Text(
                    text = "صورة مرفقة — اضغط على المصغّرة للعرض",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
        ) {
            OutlinedButton(
                onClick = {
                    galleryLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = DiwaniSizes.touchTarget)
                    .testTag("pick_attachment_gallery_btn"),
                shape = MaterialTheme.shapes.small
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(DiwaniSpacing.xs))
                Text(if (attachmentPath.isNullOrBlank()) "من المعرض" else "تغيير من المعرض", fontSize = 12.sp)
            }
            OutlinedButton(
                onClick = { openCamera() },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = DiwaniSizes.touchTarget)
                    .testTag("pick_attachment_camera_btn"),
                shape = MaterialTheme.shapes.small
            ) {
                Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(DiwaniSpacing.xs))
                Text("الكاميرا", fontSize = 12.sp)
            }
        }
    }
}
