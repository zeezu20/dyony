package com.example.utils

import android.content.Context
import org.json.JSONObject

/** One release entry bundled in assets/changelog.json (newest first). */
data class ChangelogEntry(
    val version: String,
    val date: String,
    val added: List<String> = emptyList(),
    val fixed: List<String> = emptyList(),
    val improved: List<String> = emptyList()
)

/** Safe parser: malformed JSON or wrong shapes simply yield an empty list. */
fun parseChangelog(json: String): List<ChangelogEntry> = try {
    val array = JSONObject(json).optJSONArray("versions") ?: return emptyList()
    (0 until array.length()).mapNotNull { i ->
        val obj = array.optJSONObject(i) ?: return@mapNotNull null
        val version = obj.optString("version").takeIf { it.isNotBlank() } ?: return@mapNotNull null
        fun strings(key: String) = (obj.optJSONArray(key)?.let { arr ->
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
        } ?: emptyList())
        ChangelogEntry(
            version = version,
            date = obj.optString("date"),
            added = strings("added"),
            fixed = strings("fixed"),
            improved = strings("improved")
        )
    }
} catch (t: Throwable) {
    emptyList()
}

/** Reads the bundled changelog; never throws if the asset is missing or broken. */
class ChangelogRepository(private val context: Context) {
    fun entries(): List<ChangelogEntry> = try {
        context.assets.open("changelog.json").bufferedReader().use { parseChangelog(it.readText()) }
    } catch (t: Throwable) {
        emptyList()
    }

    fun forVersion(version: String): ChangelogEntry? = entries().firstOrNull { it.version == version }
}
