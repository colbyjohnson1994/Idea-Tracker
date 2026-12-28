package com.example.ideavault.data

import android.content.Context
import android.content.Intent
import android.util.Log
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

    private companion object {
        const val TAG = "IdeaVaultUpdate"
    }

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
    private suspend fun <T> io(block: () -> T): T =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { block() }

    suspend fun checkForUpdate(): UpdateInfo? {
        Log.d(TAG, "update check started; installed version=${BuildConfig.VERSION_NAME}")
        return try {
            // Blocking OkHttp calls must run off the main thread, or StrictMode
            // throws NetworkOnMainThreadException (this silently broke updates
            // until v1.2 — see bugfix commit).
            io {
                val request = Request.Builder()
                    .url("https://api.github.com/repos/colbyjohnson1994/Idea-Tracker/releases/latest")
                    .header("User-Agent", "IdeaVault-Android")
                    .header("Accept", "application/vnd.github+json")
                    .build()
                val response = http.newCall(request).execute()
                response.use { r ->
                    val bodyText = r.body?.string()
                    Log.d(TAG, "GitHub API responded HTTP ${r.code}")
                    if (!r.isSuccessful || bodyText == null) {
                        null
                    } else {
                        val release = json.decodeFromString(Release.serializer(), bodyText)
                        Log.d(TAG, "latest release tag=${release.tag}, assets=${release.assets.map { it.name }}")
                        val apk = release.assets.firstOrNull { it.name.endsWith(".apk") }
                        if (apk == null) {
                            null
                        } else {
                            val latest = release.tag.removePrefix("v")
                            val newer = isNewer(latest, BuildConfig.VERSION_NAME)
                            Log.d(TAG, "latest=$latest installed=${BuildConfig.VERSION_NAME} newer=$newer")
                            if (newer) UpdateInfo(latest, apk.downloadUrl) else null
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "update check failed", e)
            null
        }
    }

    /**
     * Downloads the APK to the app cache. Returns the local file.
     */
    suspend fun downloadApk(context: Context, url: String): File = io {
        Log.d(TAG, "downloading update from $url")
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
        Log.d(TAG, "download complete: ${file.length()} bytes at ${file.absolutePath}")
        file
    }

    /**
     * Starts Android's package installer for the downloaded APK. The user
     * must confirm; if "install unknown apps" is off for IdeaVault, Android
     * shows that prompt first.
     */
    fun installApk(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "com.example.ideavault.update", file)
        Log.d(TAG, "handing APK to installer: $uri")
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