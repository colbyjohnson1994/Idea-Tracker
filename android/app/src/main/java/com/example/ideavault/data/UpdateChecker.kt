package com.example.ideavault.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.ideavault.BuildConfig
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Checks GitHub Releases for a newer IdeaVault version, downloads the APK,
 * and hands it to Android's package installer (the user still confirms —
 * Android never allows silent self-updates).
 *
 * The repo is public, so no token is needed for the releases API.
 */
class UpdateChecker {

    @Serializable
    private data class Asset(
        val name: String,
        @SerialName("browser_download_url") val downloadUrl: String,
    )

    @Serializable
    private data class Release(
        @SerialName("tag_name") val tag: String,
        val assets: List<Asset>,
    )

    /** Describes an available update. */
    data class UpdateInfo(
        val version: String, // e.g. "1.1" (tag without the leading v)
        val apkDownloadUrl: String,
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    /**
     * Returns non-null when the latest GitHub release is newer than the
     * installed version. Network/parse failures return null (never throw —
     * an update check must not break the app).
     */
    suspend fun checkForUpdate(): UpdateInfo? {
        return try {
            val request = Request.Builder()
                .url("https://api.github.com/repos/colbyjohnson1994/Idea-Tracker/releases/latest")
                .header("User-Agent", "IdeaVault-Android")
                .header("Accept", "application/vnd.github+json")
                .build()
            val response = http.newCall(request).execute()
            response.use { r ->
                if (!r.isSuccessful) return null
                val release = json.decodeFromString(Release.serializer(), r.body?.string() ?: return null)
                val apk = release.assets.firstOrNull { it.name.endsWith(".apk") } ?: return null
                val latest = release.tag.removePrefix("v")
                if (isNewer(latest, BuildConfig.VERSION_NAME)) {
                    UpdateInfo(latest, apk.downloadUrl)
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Downloads the APK to the app cache. Returns the local file.
     */
    suspend fun downloadApk(context: Context, url: String): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val file = File(dir, "ideavault-update.apk")
        if (file.exists()) file.delete()
        val request = Request.Builder().url(url).build()
        val response = http.newCall(request).execute()
        response.use { r ->
            if (!r.isSuccessful) error("Download failed: HTTP ${r.code}")
            val input = r.body!!.byteStream()
            file.outputStream().use { out -> input.copyTo(out) }
        }
        return file
    }

    /**
     * Starts Android's package installer for the downloaded APK. The user
     * must confirm; if "install unknown apps" is off for IdeaVault, Android
     * shows that prompt first.
     */
    fun installApk(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "com.example.ideavault.update", file)
        val intent = Intent(Intent.ACTION_VIEW, uri)
        intent.setDataAndType(uri, "application/vnd.android.package-archive")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(intent)
    }

    /** True when [candidate] is strictly newer than [current], e.g. "1.2" > "1.10" is false, "1.11" > "1.10" is true. */
    private fun isNewer(candidate: String, current: String): Boolean {
        fun parts(v: String): List<Int> = v.split('.').mapNotNull { it.trim().takeWhile { c -> c.isDigit() }.toIntOrNull() }
        val a = parts(candidate)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}