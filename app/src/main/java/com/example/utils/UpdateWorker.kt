package com.example.utils

import android.content.Context
import android.content.SharedPreferences
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.CoroutineWorker
import com.example.BuildConfig
import java.util.concurrent.TimeUnit

/** Checks GitHub every 6 hours and notifies once per newly discovered version. */
class UpdateWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val latest = UpdateChecker.checkLatest() ?: return Result.retry()
        if (isNewer(latest.version, BuildConfig.VERSION_NAME)) {
            val prefs = applicationContext.prefs()
            if (prefs.getString("last_notified_version", null) != latest.version) {
                prefs.edit()
                    .putString("last_notified_version", latest.version)
                    .putString("pending_version", latest.version)
                    .putString("pending_notes", latest.notes)
                    .putString("pending_url", latest.apkUrl)
                    .apply()
                UpdateNotifier.show(applicationContext, latest)
            }
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "diwani_update_check"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<UpdateWorker>(6, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}

internal fun Context.prefs(): SharedPreferences =
    getSharedPreferences("diwani_prefs", Context.MODE_PRIVATE)
