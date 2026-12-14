package com.example.utils

/** Parses "1.092" / "v1.092" into (major, minor); null when malformed. */
fun parseVersion(value: String): Pair<Int, Int>? {
    val parts = value.trim().removePrefix("v").split(".")
    val major = parts.getOrNull(0)?.toIntOrNull() ?: return null
    val minor = parts.getOrNull(1)?.toIntOrNull() ?: return null
    if (major < 0 || minor < 0) return null
    return major to minor
}

/** Numeric comparison of the two version parts (1.100 is newer than 1.99). */
fun isNewer(remote: String, current: String): Boolean {
    val (rMajor, rMinor) = parseVersion(remote) ?: return false
    val (cMajor, cMinor) = parseVersion(current) ?: return false
    return if (rMajor != cMajor) rMajor > cMajor else rMinor > cMinor
}

/** versionCode rule: 1.092 → 1092, 2.001 → 2001. */
fun versionCodeOf(versionName: String): Long {
    val (major, minor) = parseVersion(versionName) ?: return 1L
    return major.toLong() * 1000L + minor.toLong()
}
