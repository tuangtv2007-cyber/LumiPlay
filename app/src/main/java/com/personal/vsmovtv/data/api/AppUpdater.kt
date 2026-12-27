package com.personal.vsmovtv.data.api

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

data class UpdateInfo(
    val versionName: String,
    val releaseNotes: String,
    val apkUrl: String
)

object AppUpdater {
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/tuangtv2007-cyber/LumiPlay/releases/latest"

    fun isNewerVersion(remote: String, current: String): Boolean {
        val rParts = remote.trimStart('v', 'V').split(".").mapNotNull { it.toIntOrNull() }
        val cParts = current.trimStart('v', 'V').split(".").mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val rv = rParts.getOrElse(i) { 0 }
            val cv = cParts.getOrElse(i) { 0 }
            if (rv != cv) return rv > cv
        }
        return false
    }

    suspend fun checkLatestRelease(currentVersion: String): UpdateInfo? = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url(LATEST_RELEASE_API)
                .header("User-Agent", "LumiPlay-Android")
                .header("Accept", "application/vnd.github+json")
                .build()
            val body = VsmovApi.okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                resp.body?.string().orEmpty()
            }
            if (body.isBlank()) return@withContext null
            val root = JsonParser.parseString(body).asJsonObject
            val tag = root.get("tag_name")?.asString?.trim().orEmpty()
            val notes = root.get("body")?.asString?.trim().orEmpty()
            val assets = root.getAsJsonArray("assets") ?: return@withContext null
            var apkUrl: String? = null
            for (el in assets) {
                val obj = el.asJsonObject
                val name = obj.get("name")?.asString.orEmpty()
                if (name.endsWith(".apk", ignoreCase = true)) {
                    apkUrl = obj.get("browser_download_url")?.asString
                    break
                }
            }
            if (tag.isBlank() || apkUrl.isNullOrBlank()) return@withContext null
            if (!isNewerVersion(tag, currentVersion)) return@withContext null
            UpdateInfo(versionName = tag, releaseNotes = notes, apkUrl = apkUrl)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun downloadAndInstall(
        context: Context,
        apkUrl: String,
        onProgress: (Int) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val outFile = File(dir, "lumiplay-update.apk")
            if (outFile.exists()) outFile.delete()

            val req = Request.Builder()
                .url(apkUrl)
                .header("User-Agent", "LumiPlay-Android")
                .build()

            VsmovApi.okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext Result.failure(Exception("HTTP ${resp.code}"))
                val body = resp.body ?: return@withContext Result.failure(Exception("Empty body"))
                val total = body.contentLength().coerceAtLeast(1L)
                body.byteStream().use { input ->
                    FileOutputStream(outFile).use { output ->
                        val buf = ByteArray(16 * 1024)
                        var downloaded = 0L
                        var lastPct = -1
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            downloaded += read
                            val pct = ((downloaded * 100) / total).toInt().coerceIn(0, 100)
                            if (pct != lastPct) {
                                lastPct = pct
                                onProgress(pct)
                            }
                        }
                    }
                }
            }

            withContext(Dispatchers.Main) {
                val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
                } else {
                    android.net.Uri.fromFile(outFile)
                }
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(intent)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
