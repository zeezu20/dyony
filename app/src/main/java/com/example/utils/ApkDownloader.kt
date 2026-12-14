package com.example.utils

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import java.io.File

object ApkDownloader {

    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    fun download(context: Context, url: String) {
        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "updates")
        dir.mkdirs()
        val file = File(dir, "diwani-update.apk")
        if (file.exists()) file.delete()

        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle("تحديث ديوني")
            .setDescription("جارٍ تنزيل الإصدار الجديد")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationUri(Uri.fromFile(file))
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)

        val manager = context.getSystemService(DownloadManager::class.java)
        val id = manager.enqueue(request)
        context.prefs().edit()
            .putLong("update_download_id", id)
            .putString("update_download_path", file.absolutePath)
            .apply()
    }
}
