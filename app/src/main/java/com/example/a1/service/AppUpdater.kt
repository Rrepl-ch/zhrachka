package com.example.a1.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.a1.BuildConfig
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdateInfo(
    val versionName: String,
    val tagName: String,
    val releaseNotes: String,
    val downloadUrl: String,
    val assetName: String,
    val sizeBytes: Long,
    val htmlUrl: String
) {
    val sizeMbText: String
        get() = if (sizeBytes > 0) String.format(java.util.Locale.US, "%.1f МБ", sizeBytes / (1024.0 * 1024.0)) else ""
}

/**
 * Автообновление приложения напрямую через GitHub Releases (Rrepl-ch/zhrachka).
 */
class AppUpdater {

    suspend fun checkForUpdate(): Result<AppUpdateInfo?> = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val endpoint = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Zhrachka-Android/${BuildConfig.VERSION_NAME}")
            }

            val code = conn.responseCode
            if (code == 404) {
                return@withContext Result.success(null)
            }
            if (code !in 200..299) {
                return@withContext Result.failure(
                    IllegalStateException("GitHub вернул код $code.")
                )
            }

            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val root = JsonParser.parseString(body).asJsonObject
            val tagName = root.get("tag_name")?.let { if (it.isJsonNull) null else it.asString.trim() }
                ?: return@withContext Result.success(null)
            val remoteVersion = tagName.removePrefix("v").removePrefix("V").trim()
            val htmlUrl = root.get("html_url")?.let { if (it.isJsonNull) "" else it.asString }.orEmpty()
            val notes = root.get("body")?.let { if (it.isJsonNull) "" else it.asString.trim() }.orEmpty()

            if (!isNewerVersion(remoteVersion, BuildConfig.VERSION_NAME)) {
                return@withContext Result.success(null)
            }

            val assets = root.getAsJsonArray("assets") ?: return@withContext Result.success(null)
            var apkUrl: String? = null
            var apkName = "zhrachka-update.apk"
            var apkSize = 0L

            for (elem in assets) {
                if (!elem.isJsonObject) continue
                val asset = elem.asJsonObject
                val name = asset.get("name")?.let { if (it.isJsonNull) "" else it.asString }.orEmpty()
                if (name.endsWith(".apk", ignoreCase = true)) {
                    apkUrl = asset.get("browser_download_url")?.let { if (it.isJsonNull) null else it.asString }
                    apkName = name
                    apkSize = asset.get("size")?.let { if (it.isJsonNull) 0L else runCatching { it.asLong }.getOrDefault(0L) } ?: 0L
                    break
                }
            }

            if (apkUrl.isNullOrBlank()) {
                return@withContext Result.success(null)
            }

            Result.success(
                AppUpdateInfo(
                    versionName = remoteVersion,
                    tagName = tagName,
                    releaseNotes = notes,
                    downloadUrl = apkUrl,
                    assetName = apkName,
                    sizeBytes = apkSize,
                    htmlUrl = htmlUrl
                )
            )
        } catch (e: Exception) {
            Result.failure(Exception("Ошибка проверки обновлений: ${e.localizedMessage ?: e.javaClass.simpleName}", e))
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun downloadApk(
        context: Context,
        updateInfo: AppUpdateInfo,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            // Чистим старые скачанные APK
            updatesDir.listFiles()?.forEach { old ->
                if (old.isFile && old.name != updateInfo.assetName) {
                    runCatching { old.delete() }
                }
            }
            val targetFile = File(updatesDir, updateInfo.assetName.replace(Regex("[^a-zA-Z0-9._-]"), "_"))

            var currentUrl = updateInfo.downloadUrl
            var redirects = 0
            while (redirects < 6) {
                conn?.disconnect()
                conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 15_000
                    readTimeout = 60_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "Zhrachka-Android/${BuildConfig.VERSION_NAME}")
                }
                val code = conn.responseCode
                if (code in 301..308) {
                    val location = conn.getHeaderField("Location") ?: break
                    currentUrl = location
                    redirects++
                    continue
                }
                break
            }

            val finalConn = conn ?: return@withContext Result.failure(IllegalStateException("Не удалось подключиться."))
            if (finalConn.responseCode !in 200..299) {
                return@withContext Result.failure(
                    IllegalStateException("Ошибка загрузки APK (HTTP ${finalConn.responseCode}).")
                )
            }

            val total = finalConn.contentLengthLong.takeIf { it > 0 } ?: updateInfo.sizeBytes
            var downloaded = 0L
            finalConn.inputStream.use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (total > 0) {
                            onProgress((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                    output.flush()
                }
            }
            onProgress(1f)
            Result.success(targetFile)
        } catch (e: Exception) {
            Result.failure(Exception("Не удалось скачать обновление: ${e.localizedMessage ?: e.javaClass.simpleName}", e))
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Запускает системный установщик APK. Возвращает true, если установщик открыт,
     * или false, если сначала нужно разрешить установку из неизвестных источников.
     */
    fun launchInstaller(context: Context, apkFile: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(permIntent)
            return false
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        return true
    }

    companion object {
        const val GITHUB_OWNER = "Rrepl-ch"
        const val GITHUB_REPO = "zhrachka"
        const val RELEASES_PAGE_URL = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases"

        fun isNewerVersion(remote: String, current: String): Boolean {
            val rParts = remote.split(".", "-", "_").mapNotNull { it.toIntOrNull() }
            val cParts = current.split(".", "-", "_").mapNotNull { it.toIntOrNull() }
            val maxLen = maxOf(rParts.size, cParts.size)
            for (i in 0 until maxLen) {
                val r = rParts.getOrElse(i) { 0 }
                val c = cParts.getOrElse(i) { 0 }
                if (r > c) return true
                if (r < c) return false
            }
            return false
        }
    }
}
