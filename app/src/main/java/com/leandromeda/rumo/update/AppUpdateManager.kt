package com.leandromeda.rumo.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.leandromeda.rumo.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val tagName: String,
    val versionName: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val apkDownloadUrl: String?,
    val apkFileName: String,
    val apkSizeBytes: Long,
    val releaseHtmlUrl: String
)

sealed interface AppUpdateState {
    data object Idle : AppUpdateState
    data object Checking : AppUpdateState
    data object UpToDate : AppUpdateState
    data class Available(val info: AppUpdateInfo) : AppUpdateState
    data class Downloading(
        val info: AppUpdateInfo,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : AppUpdateState {
        val progress: Float
            get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    }

    data class ReadyToInstall(
        val info: AppUpdateInfo,
        val apkPath: String,
        val needsPermission: Boolean
    ) : AppUpdateState

    data class Error(
        val message: String,
        val fallbackUrl: String = RELEASES_PAGE_URL
    ) : AppUpdateState
}

sealed interface InstallLaunchResult {
    data object Launched : InstallLaunchResult
    data object NeedsPermission : InstallLaunchResult
    data class Failed(val message: String) : InstallLaunchResult
}

private const val RELEASES_API_URL = "https://api.github.com/repos/Leandromeda/rumo/releases/latest"
private const val RELEASES_PAGE_URL = "https://github.com/Leandromeda/rumo/releases"

/**
 * Checks GitHub Releases for newer signed Rumo versions, downloads the APK directly inside
 * the app with progress reporting, and triggers Android's system package installer.
 */
object AppUpdateManager {

    private val json = Json { ignoreUnknownKeys = true }

    private val apiClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun checkLatestRelease(
        currentVersion: String = BuildConfig.VERSION_NAME
    ): Result<AppUpdateInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(RELEASES_API_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "RumoAndroid/$currentVersion")
                .build()

            apiClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("Servidor GitHub retornou HTTP ${response.code}.")
                }
                val body = response.body?.string().orEmpty()
                val info = parseLatestReleaseJson(body)
                    ?: throw IllegalStateException("Não foi possível ler os dados da última versão.")
                if (isNewerVersion(info.tagName, currentVersion)) info else null
            }
        }
    }

    internal fun parseLatestReleaseJson(rawJson: String): AppUpdateInfo? {
        if (rawJson.isBlank()) return null
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return null
        val tagName = root["tag_name"]?.jsonPrimitive?.content?.trim().orEmpty()
        if (tagName.isBlank()) return null
        val cleanVersion = normalizeVersion(tagName)
        val title = root["name"]?.jsonPrimitive?.content?.trim().orEmpty().ifBlank { "Rumo $tagName" }
        val notes = root["body"]?.jsonPrimitive?.content?.trim().orEmpty()
        val htmlUrl = root["html_url"]?.jsonPrimitive?.content?.trim().orEmpty().ifBlank { RELEASES_PAGE_URL }

        val assets = root["assets"]?.jsonArray.orEmpty()
        val apkAsset = assets.mapNotNull { runCatching { it.jsonObject }.getOrNull() }
            .firstOrNull { asset ->
                val name = asset["name"]?.jsonPrimitive?.content.orEmpty()
                name.endsWith(".apk", ignoreCase = true)
            }

        val apkUrl = apkAsset?.get("browser_download_url")?.jsonPrimitive?.content?.trim()
        val apkName = apkAsset?.get("name")?.jsonPrimitive?.content?.trim()
            ?.ifBlank { "Rumo-$tagName.apk" } ?: "Rumo-$tagName.apk"
        val apkSize = apkAsset?.get("size")?.jsonPrimitive?.longOrNull ?: 0L

        return AppUpdateInfo(
            tagName = tagName,
            versionName = cleanVersion,
            releaseTitle = title,
            releaseNotes = notes,
            apkDownloadUrl = apkUrl,
            apkFileName = apkName,
            apkSizeBytes = apkSize,
            releaseHtmlUrl = htmlUrl
        )
    }

    /**
     * Semver numeric comparison (e.g. "v1.10.0" > "1.9.3", "v1.6.0" == "1.6.0-debug").
     */
    fun isNewerVersion(remoteVersion: String, currentVersion: String): Boolean {
        val remoteParts = parseVersionParts(remoteVersion)
        val currentParts = parseVersionParts(currentVersion)
        if (remoteParts.isEmpty() || currentParts.isEmpty()) return false
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }

    private fun normalizeVersion(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V").substringBefore("-")

    private fun parseVersionParts(raw: String): List<Int> =
        normalizeVersion(raw)
            .split(".")
            .mapNotNull { it.trim().toIntOrNull() }

    suspend fun downloadUpdateApk(
        context: Context,
        info: AppUpdateInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val downloadUrl = info.apkDownloadUrl
                ?: throw IllegalStateException("APK não encontrado nesta release.")

            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            // Clean previous update files so cache doesn't accumulate
            updatesDir.listFiles()?.forEach { old -> runCatching { old.delete() } }

            val safeName = info.apkFileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val tempFile = File(updatesDir, "$safeName.part")
            val finalFile = File(updatesDir, safeName)

            val request = Request.Builder()
                .url(downloadUrl)
                .header("User-Agent", "RumoAndroid/${BuildConfig.VERSION_NAME}")
                .build()

            downloadClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("Falha no download (HTTP ${response.code}).")
                }
                val body = response.body ?: throw IllegalStateException("Resposta vazia ao baixar APK.")
                val total = body.contentLength().takeIf { it > 0L } ?: info.apkSizeBytes

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var downloaded = 0L
                        var lastReport = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastReport >= 120L || downloaded == total) {
                                lastReport = now
                                onProgress(downloaded, total)
                            }
                        }
                        output.flush()
                        onProgress(downloaded, if (total > 0L) total else downloaded)
                    }
                }
            }

            if (finalFile.exists()) finalFile.delete()
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }
            finalFile
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): InstallLaunchResult {
        if (!apkFile.exists() || apkFile.length() <= 0L) {
            return InstallLaunchResult.Failed("Arquivo de atualização não encontrado. Tente baixar novamente.")
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(settingsIntent) }
            return InstallLaunchResult.NeedsPermission
        }

        return runCatching {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            InstallLaunchResult.Launched
        }.getOrElse { err ->
            InstallLaunchResult.Failed(err.message ?: "Não foi possível abrir o instalador do Android.")
        }
    }

    fun formatBytesMb(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale("pt", "BR"), "%.1f MB", mb)
    }
}
