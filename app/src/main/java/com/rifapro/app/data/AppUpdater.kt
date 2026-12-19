package com.rifapro.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.rifapro.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

class AppUpdater(
    private val context: Context,
    private val githubRepo: String = BuildConfig.GITHUB_REPO,
    private val apiBaseUrl: String = BuildConfig.API_BASE_URL
) {
    private val json = Json { ignoreUnknownKeys = true }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun checkForUpdate(): Result<ReleaseInfo?> = withContext(Dispatchers.IO) {
        val githubResult = runCatching { fetchFromGitHub() }
        if (githubResult.isSuccess) return@withContext githubResult
        runCatching { fetchFromWorkerFallback() }
    }

    private fun fetchFromGitHub(): ReleaseInfo? {
        val request = Request.Builder()
            .url("https://api.github.com/repos/$githubRepo/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "RifaPro-Android/${BuildConfig.VERSION_NAME}")
            .build()

        client.newCall(request).execute().use { resp ->
            if (resp.code == 404) return null
            if (!resp.isSuccessful) error("GitHub HTTP ${resp.code}")
            val body = resp.body?.string().orEmpty()
            val obj = json.parseToJsonElement(body).jsonObject
            val tag = obj["tag_name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val version = tag.removePrefix("v").removePrefix("V")
            val assets = obj["assets"]?.jsonArray.orEmpty()
            val apkAsset = assets.firstOrNull {
                it.jsonObject["name"]?.jsonPrimitive?.contentOrNull
                    ?.endsWith(".apk", ignoreCase = true) == true
            }?.jsonObject

            return ReleaseInfo(
                tagName = tag,
                version = version,
                title = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "Versión $tag" },
                notes = obj["body"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                publishedAt = obj["published_at"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                htmlUrl = obj["html_url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                apkName = apkAsset?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty(),
                apkSize = apkAsset?.get("size")?.jsonPrimitive?.longOrNull ?: 0L,
                downloadUrl = apkAsset?.get("browser_download_url")?.jsonPrimitive?.contentOrNull.orEmpty()
            )
        }
    }

    private fun fetchFromWorkerFallback(): ReleaseInfo? {
        val request = Request.Builder()
            .url("${apiBaseUrl.trimEnd('/')}/api/version")
            .header("User-Agent", "RifaPro-Android/${BuildConfig.VERSION_NAME}")
            .build()

        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) error("Servidor HTTP ${resp.code}")
            val body = resp.body?.string().orEmpty()
            val obj = json.parseToJsonElement(body).jsonObject
            if (obj["ok"]?.jsonPrimitive?.booleanOrNull == false) return null
            val tag = obj["tagName"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (tag.isBlank()) return null
            return ReleaseInfo(
                tagName = tag,
                version = obj["version"]?.jsonPrimitive?.contentOrNull ?: tag.removePrefix("v"),
                title = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "Versión $tag" },
                notes = obj["notes"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                publishedAt = obj["publishedAt"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                htmlUrl = obj["htmlUrl"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                apkName = obj["apkName"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                apkSize = obj["apkSize"]?.jsonPrimitive?.longOrNull ?: 0L,
                downloadUrl = obj["downloadUrl"]?.jsonPrimitive?.contentOrNull.orEmpty()
            )
        }
    }

    suspend fun downloadApk(
        release: ReleaseInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(release.downloadUrl.startsWith("https://")) {
                "Enlace de descarga no válido."
            }
            val dir = File(context.cacheDir, "updates").apply {
                mkdirs()
                listFiles()?.forEach { it.delete() }
            }
            val apkFile = File(dir, "rifapro-update.apk")

            val request = Request.Builder()
                .url(release.downloadUrl)
                .header("User-Agent", "RifaPro-Android/${BuildConfig.VERSION_NAME}")
                .build()

            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) error("Descarga fallida (HTTP ${resp.code})")
                val body = resp.body ?: error("Respuesta vacía")
                val total = if (body.contentLength() > 0) body.contentLength() else release.apkSize
                body.byteStream().use { input ->
                    FileOutputStream(apkFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var downloaded = 0L
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            output.write(buffer, 0, read)
                            downloaded += read
                            onProgress(downloaded, total)
                        }
                    }
                }
            }
            require(apkFile.exists() && apkFile.length() > 500_000L) {
                "El archivo descargado parece estar incompleto."
            }
            apkFile
        }
    }

    fun canInstallPackages(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    fun installApk(apkFile: File): Result<Unit> = runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
