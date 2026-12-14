package com.example.utils

import org.json.JSONObject

/** Reads the newest GitHub release: tag, notes and the first .apk asset. */
fun parseLatestRelease(json: String): UpdateInfo? = try {
    val obj = JSONObject(json)
    val version = obj.optString("tag_name").trim().removePrefix("v")
    val apkUrl = obj.optJSONArray("assets")?.let { assets ->
        (0 until assets.length()).firstNotNullOfOrNull { i ->
            val asset = assets.optJSONObject(i) ?: return@firstNotNullOfOrNull null
            val name = asset.optString("name")
            val url = asset.optString("browser_download_url")
            if (name.endsWith(".apk", ignoreCase = true) && url.startsWith("https://")) url else null
        }
    }
    if (version.isBlank() || apkUrl.isNullOrBlank()) null
    else UpdateInfo(version, obj.optString("body"), apkUrl)
} catch (t: Throwable) {
    null
}
