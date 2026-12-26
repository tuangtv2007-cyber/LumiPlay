package com.personal.vsmovtv.data.api

import android.net.Uri
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.personal.vsmovtv.data.model.EpisodeItem
import com.personal.vsmovtv.data.model.ResolvedStream
import com.personal.vsmovtv.data.model.SubtitleTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

object StreamResolver {

    private val client = VsmovApi.okHttpClient

    suspend fun resolve(episode: EpisodeItem): ResolvedStream = withContext(Dispatchers.IO) {
        val directM3u8 = episode.linkM3u8?.takeIf { it.isNotBlank() }
        val embedUrl = episode.linkEmbed?.takeIf { it.isNotBlank() } ?: ""

        if (directM3u8 != null) {
            return@withContext ResolvedStream(
                m3u8Url = directM3u8,
                embedUrl = embedUrl.ifBlank { directM3u8 },
                referer = VsmovApi.BASE_URL
            )
        }

        if (embedUrl.isBlank()) {
            return@withContext ResolvedStream(
                m3u8Url = null,
                embedUrl = "",
                referer = VsmovApi.BASE_URL
            )
        }

        val parsedUri = Uri.parse(embedUrl)
        val origin = "${parsedUri.scheme}://${parsedUri.host}/"

        // If this is a cobephim.help episode page (/phim/{slug}/tap-...), extract its iframe#embed-player URL
        if (embedUrl.contains("/phim/") && embedUrl.contains("/tap-")) {
            try {
                val pageReq = Request.Builder()
                    .url(embedUrl)
                    .header("User-Agent", VsmovApi.USER_AGENT)
                    .header("Referer", origin)
                    .build()
                val pageHtml = client.newCall(pageReq).execute().use { resp ->
                    if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
                }
                val iframeUrl = Regex("""id="embed-player"[^>]*src="([^"]+)"""")
                    .find(pageHtml)?.groupValues?.get(1)
                    ?: Regex("""https?://[^"'\s<>]+/embed/\d+[^"'\s<>]*""").find(pageHtml)?.value
                if (!iframeUrl.isNullOrBlank()) {
                    return@withContext ResolvedStream(
                        m3u8Url = null,
                        embedUrl = iframeUrl,
                        referer = origin
                    )
                }
            } catch (_: Exception) {
            }
            return@withContext ResolvedStream(
                m3u8Url = null,
                embedUrl = embedUrl,
                referer = origin
            )
        }

        try {
            val req = Request.Builder()
                .url(embedUrl)
                .header("Referer", VsmovApi.BASE_URL)
                .header("User-Agent", VsmovApi.USER_AGENT)
                .build()

            val html = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
            }

            if (html.isNotBlank()) {
                val baseUrl = Regex("""const\s+baseUrl\s*=\s*["']([^"']+)["']""")
                    .find(html)?.groupValues?.get(1)?.trimEnd('/') ?: origin.trimEnd('/')
                val videoHash = Regex("""const\s+videoHash\s*=\s*["']([^"']+)["']""")
                    .find(html)?.groupValues?.get(1)
                val enableSigned = Regex("""enableSignedUrl\s*:\s*(true|false)""")
                    .find(html)?.groupValues?.get(1) == "true"
                val signedMasterUrl = Regex("""signedMasterUrl\s*:\s*["']([^"']*)["']""")
                    .find(html)?.groupValues?.get(1)?.takeIf { it.isNotBlank() }

                val m3u8Url = when {
                    enableSigned && signedMasterUrl != null -> signedMasterUrl
                    videoHash != null -> "$baseUrl/stream/$videoHash/master.m3u8"
                    else -> Regex("""https?://[^"'\s<>]+\.m3u8[^"'\s<>]*""")
                        .find(html)?.value
                }

                val subtitles = parseSubtitles(html, baseUrl)

                return@withContext ResolvedStream(
                    m3u8Url = m3u8Url,
                    embedUrl = embedUrl,
                    referer = origin,
                    subtitles = subtitles
                )
            }
        } catch (_: Exception) {
            // Fall back to embed WebView if HTML parsing fails
        }

        ResolvedStream(
            m3u8Url = null,
            embedUrl = embedUrl,
            referer = origin
        )
    }

    private fun parseSubtitles(html: String, baseUrl: String): List<SubtitleTrack> {
        val match = Regex("""subtitles\s*:\s*(\[[\s\S]*?])""").find(html) ?: return emptyList()
        return try {
            val array = JsonParser.parseString(match.groupValues[1]).asJsonArray
            array.mapNotNull { el ->
                val obj = el.asJsonObject
                val rawUrl = obj.get("url")?.asString ?: return@mapNotNull null
                val fullUrl = if (rawUrl.startsWith("http")) rawUrl else "$baseUrl$rawUrl"
                val name = obj.get("name")?.asString ?: "Phụ đề"
                val code = obj.get("code")?.asString ?: "vi"
                val displayName = when {
                    code.startsWith("vi", ignoreCase = true) -> "Tiếng Việt"
                    code.startsWith("en", ignoreCase = true) -> "English"
                    else -> name
                }
                SubtitleTrack(name = displayName, code = code, url = fullUrl)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
