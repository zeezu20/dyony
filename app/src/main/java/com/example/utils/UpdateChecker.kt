package com.example.utils

import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/** Fetches GitHub's latest release on a background thread; never throws. */
object UpdateChecker {

    suspend fun checkLatest(): UpdateInfo? = withContext(Dispatchers.IO) {
        try {
            val connection = URL(UPDATE_JSON_URL).openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.setRequestProperty("User-Agent", "Diwani-Android")
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            val code = connection.responseCode
            if (code !in 200..299) {
                connection.disconnect()
                return@withContext null
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            connection.disconnect()
            parseLatestRelease(body)
        } catch (t: Throwable) {
            null
        }
    }

    suspend fun checkForUpdate(): UpdateInfo? {
        val latest = checkLatest() ?: return null
        return latest.takeIf { isNewer(it.version, BuildConfig.VERSION_NAME) }
    }
}
