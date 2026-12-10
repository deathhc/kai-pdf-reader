package com.kaipdf.reader.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.kaipdf.reader.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseUpdateInfo(
    val versionName: String,
    val changelog: String,
    val apkUrl: String,
    val apkFileName: String,
    val apkSizeBytes: Long,
    val releasePageUrl: String
)

object AppUpdater {

    private const val REPO_OWNER = "deathhc"
    private const val REPO_NAME = "kai-pdf-reader"
    private const val LATEST_RELEASE_API =
        "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"
    private const val FALLBACK_UPDATE_JSON =
        "https://raw.githubusercontent.com/$REPO_OWNER/$REPO_NAME/main/update.json"
    private const val RELEASES_PAGE =
        "https://github.com/$REPO_OWNER/$REPO_NAME/releases/latest"

    /**
     * Checks GitHub Releases API for a newer version, automatically falling back to
     * raw update.json if the GitHub API is rate-limited on shared networks.
     * Returns null if already up to date.
     */
    suspend fun checkForUpdate(): ReleaseUpdateInfo? = withContext(Dispatchers.IO) {
        val currentVersion = BuildConfig.VERSION_NAME
        val candidate = fetchFromGitHubApi() ?: fetchFromUpdateJson() ?: return@withContext null
        if (isNewerVersion(candidate.versionName, currentVersion)) {
            candidate
        } else {
            null
        }
    }

    private fun fetchFromGitHubApi(): ReleaseUpdateInfo? {
        return try {
            val conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 10000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "KaiPdfReader-Android/${BuildConfig.VERSION_NAME}")
            }
            try {
                if (conn.responseCode !in 200..299) return null
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                val tagName = json.optString("tag_name", "").trim()
                val versionClean = tagName.removePrefix("v").removePrefix("V").trim()
                if (versionClean.isEmpty()) return null

                val changelog = json.optString("body", "").trim()
                    .ifBlank { "Pembaruan performa dan perbaikan terbaru." }
                val htmlUrl = json.optString("html_url", RELEASES_PAGE).ifBlank { RELEASES_PAGE }

                val assets = json.optJSONArray("assets")
                var apkUrl = ""
                var apkName = "Kai-PDF-Reader-v$versionClean.apk"
                var apkSize = 0L

                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        val name = asset.optString("name", "")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url", "")
                            apkName = name
                            apkSize = asset.optLong("size", 0L)
                            break
                        }
                    }
                }
                if (apkUrl.isBlank()) return null

                ReleaseUpdateInfo(
                    versionName = versionClean,
                    changelog = changelog,
                    apkUrl = apkUrl,
                    apkFileName = apkName,
                    apkSizeBytes = apkSize,
                    releasePageUrl = htmlUrl
                )
            } finally {
                conn.disconnect()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchFromUpdateJson(): ReleaseUpdateInfo? {
        return try {
            val conn = (URL(FALLBACK_UPDATE_JSON).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 10000
                setRequestProperty("User-Agent", "KaiPdfReader-Android/${BuildConfig.VERSION_NAME}")
            }
            try {
                if (conn.responseCode !in 200..299) return null
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                val versionClean = json.optString("versionName", "")
                    .removePrefix("v")
                    .removePrefix("V")
                    .trim()
                val apkUrl = json.optString("apkUrl", "").trim()
                if (versionClean.isEmpty() || apkUrl.isEmpty()) return null

                val changelog = json.optString("changelog", "").trim()
                    .ifBlank { "Pembaruan versi terbaru tersedia." }
                val apkName = apkUrl.substringAfterLast('/').ifBlank { "Kai-PDF-Reader-v$versionClean.apk" }

                ReleaseUpdateInfo(
                    versionName = versionClean,
                    changelog = changelog,
                    apkUrl = apkUrl,
                    apkFileName = apkName,
                    apkSizeBytes = 0L,
                    releasePageUrl = RELEASES_PAGE
                )
            } finally {
                conn.disconnect()
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun downloadApk(
        context: Context,
        info: ReleaseUpdateInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Clean old update APKs
        updatesDir.listFiles()?.forEach { it.delete() }

        val safeName = info.apkFileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val outFile = File(updatesDir, safeName)

        var currentUrl = info.apkUrl
        var redirects = 0
        var conn: HttpURLConnection
        while (true) {
            conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 15000
                readTimeout = 30000
                setRequestProperty("User-Agent", "KaiPdfReader-Android/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308) && redirects < 6) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) throw IllegalStateException("Redirect URL kosong")
                currentUrl = loc
                redirects++
            } else {
                break
            }
        }

        try {
            if (conn.responseCode !in 200..299) {
                throw IllegalStateException("Server mengembalikan kode ${conn.responseCode}")
            }
            val total = conn.contentLengthLong.let { if (it > 0L) it else info.apkSizeBytes }
            var downloaded = 0L
            conn.inputStream.use { input ->
                FileOutputStream(outFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var read: Int
                    var lastReport = 0L
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastReport >= 120L) {
                            lastReport = now
                            onProgress(downloaded, total)
                        }
                    }
                }
            }
            onProgress(downloaded, total.coerceAtLeast(downloaded))
            outFile
        } finally {
            conn.disconnect()
        }
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openUnknownSourcesSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File) {
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    internal fun isNewerVersion(remote: String, current: String): Boolean {
        val rParts = remote.removePrefix("v").removePrefix("V")
            .split(".")
            .map { it.takeWhile { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }
        val cParts = current.removePrefix("v").removePrefix("V")
            .split(".")
            .map { it.takeWhile { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }
}
