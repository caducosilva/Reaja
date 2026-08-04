package com.reaja.app.update

data class AppRelease(
    val tagName: String,
    val versionCode: Int,
    val versionName: String,
    val body: String,
    val apkDownloadUrl: String,
    val htmlUrl: String
)
