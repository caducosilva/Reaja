package com.reaja.app.update

import android.content.Context
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.reaja.app.AppConstants
import com.reaja.app.BuildConfig
import com.reaja.app.MainActivity
import com.reaja.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object UpdateChecker {

    private const val CHANNEL_ID = "reaja_updates"
    private const val NOTIFICATION_ID = 1001

    suspend fun checkForUpdate(context: Context): AppRelease? = withContext(Dispatchers.IO) {
        val url = URL(
            "https://api.github.com/repos/${AppConstants.GITHUB_OWNER}/${AppConstants.GITHUB_REPO}/releases/latest"
        )
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 12_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Reaja/${BuildConfig.VERSION_NAME}")
        }

        try {
            if (conn.responseCode != 200) return@withContext null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            parseRelease(body)
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    fun isNewer(release: AppRelease): Boolean {
        if (release.versionCode > BuildConfig.VERSION_CODE) return true
        return compareSemVer(release.versionName, BuildConfig.VERSION_NAME) > 0
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Atualizacoes do Reaja",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Avisos quando sai uma versão nova no GitHub"
        }
        manager.createNotificationChannel(channel)
    }

    fun notifyUpdateAvailable(context: Context, release: AppRelease) {
        ensureChannel(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_UPDATE_AVAILABLE, true)
            putExtra(EXTRA_APK_URL, release.apkDownloadUrl)
            putExtra(EXTRA_VERSION_NAME, release.versionName)
            putExtra(EXTRA_RELEASE_NOTES, release.body)
            putExtra(EXTRA_HTML_URL, release.htmlUrl)
        }
        val pending = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reaja)
            .setContentTitle("Nova versão do Reaja: ${release.versionName}")
            .setContentText("Toque para atualizar")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    release.body.ifBlank { "Há uma atualização disponível." }
                )
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
        }
    }

    private fun parseRelease(json: String): AppRelease? {
        val root = JSONObject(json)
        val tag = root.optString("tag_name").ifBlank { return null }
        val htmlUrl = root.optString("html_url")
        val notes = root.optString("body").orEmpty()
        val versionName = tag.removePrefix("v")

        val assets = root.optJSONArray("assets") ?: return null
        var apkUrl: String? = null
        for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            val name = asset.optString("name").lowercase()
            if (name.endsWith(".apk")) {
                apkUrl = asset.optString("browser_download_url")
                break
            }
        }
        if (apkUrl.isNullOrBlank()) return null

        val versionCode = extractVersionCode(notes, versionName)

        return AppRelease(
            tagName = tag,
            versionCode = versionCode,
            versionName = versionName,
            body = notes,
            apkDownloadUrl = apkUrl,
            htmlUrl = htmlUrl
        )
    }

    private fun extractVersionCode(notes: String, versionName: String): Int {
        val regex = Regex("""versionCode\s*[:=]\s*(\d+)""", RegexOption.IGNORE_CASE)
        regex.find(notes)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
        return parseVersionCode(versionName) ?: 0
    }

    fun parseVersionCode(versionName: String): Int? {
        val clean = versionName.trim().removePrefix("v")
        if (clean.all { it.isDigit() }) return clean.toIntOrNull()
        val parts = clean.split(".")
        if (parts.isEmpty()) return null
        val major = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val minor = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val patch = parts.getOrNull(2)?.toIntOrNull() ?: 0
        return major * 10_000 + minor * 100 + patch
    }

    fun compareSemVer(a: String, b: String): Int {
        fun parts(v: String): List<Int> =
            v.trim().removePrefix("v").split(".").map { it.toIntOrNull() ?: 0 }
        val pa = parts(a)
        val pb = parts(b)
        val max = maxOf(pa.size, pb.size)
        for (i in 0 until max) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }

    const val EXTRA_UPDATE_AVAILABLE = "reaja_update_available"
    const val EXTRA_APK_URL = "reaja_apk_url"
    const val EXTRA_VERSION_NAME = "reaja_version_name"
    const val EXTRA_RELEASE_NOTES = "reaja_release_notes"
    const val EXTRA_HTML_URL = "reaja_html_url"
}
