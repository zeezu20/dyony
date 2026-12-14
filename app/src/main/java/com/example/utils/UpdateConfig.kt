package com.example.utils

/** Single place to change the hosting repository (public GitHub repo: USER/REPO). */
const val GITHUB_REPO = "zeezu20/dyony"
const val UPDATE_JSON_URL = "https://api.github.com/repos/$GITHUB_REPO/releases/latest"

data class UpdateInfo(
    val version: String,
    val notes: String,
    val apkUrl: String
)
