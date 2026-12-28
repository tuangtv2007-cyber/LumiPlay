package com.personal.vsmovtv.data.api

import com.google.gson.JsonParser
import com.personal.vsmovtv.data.local.LocalStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request

/**
 * Fetches central domain config from https://lumiplay.cv/sources.json
 * and automatically updates source domains in LocalStore without requiring an APK update.
 */
object RemoteSourceSync {
    private const val REMOTE_SOURCES_URL = "https://lumiplay.cv/sources.json"

    suspend fun syncFromRemote(localStore: LocalStore): Boolean = withTimeoutOrNull(6000L) {
        withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder()
                    .url("$REMOTE_SOURCES_URL?t=${System.currentTimeMillis() / 60000}")
                    .header("User-Agent", "LumiPlay-Android")
                    .build()
                val body = VsmovApi.okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext false
                    resp.body?.string().orEmpty()
                }
            if (body.isBlank()) return@withContext false

            val root = JsonParser.parseString(body).asJsonObject
            val arr = root.getAsJsonArray("sources") ?: return@withContext false
            var changed = false

            for (el in arr) {
                val obj = el.asJsonObject
                val id = obj.get("id")?.asString?.trim().orEmpty()
                val url = obj.get("url")?.asString?.trim().orEmpty()
                if (id.isBlank() || url.isBlank()) continue
                val current = localStore.apiSources.value.firstOrNull { it.id == id }
                if (current != null && current.url != LocalStore.normalizeBaseUrl(url)) {
                    localStore.updateApiSourceUrl(id, url)
                    changed = true
                }
            }
            if (changed) {
                localStore.applyActiveSourcesToClients()
            }
            true
            } catch (_: Exception) {
                false
            }
        }
    } ?: false
}
