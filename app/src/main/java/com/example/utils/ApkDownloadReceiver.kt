package com.example.utils

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File

/** Opens the package installer once the update APK has finished downloading. */
class ApkDownloadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
        val prefs = context.prefs()
        val expectedId = prefs.getLong("update_download_id", -1L)
        val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
        if (expectedId == -1L || id != expectedId) return

        val path = prefs.getString("update_download_path", null) ?: return
        val file = File(path)
        if (!file.exists() || file.length() <= 0L) {
            Toast.makeText(context, "تعذر تنزيل ملف التحديث", Toast.LENGTH_LONG).show()
            return
        }

        val uri = try {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (t: Throwable) {
            Toast.makeText(context, "تعذر فتح ملف التحديث", Toast.LENGTH_LONG).show()
            return
        }

        if (!ApkDownloader.canInstall(context)) {
            val settings = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(settings)
            Toast.makeText(context, "السماح بتثبيت التطبيقات من مصادر غير معروفة مطلوب للتحديث", Toast.LENGTH_LONG).show()
            return
        }

        val install = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(install)
    }
}
